<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast, showDialog } from 'vant'
import { getProduct } from '@/api/product'
import { getPublicSettings } from '@/api/setting'
import { useUserStore } from '@/stores/user'
import { formatPrice, parseImages, parseSpecOptions, stockClass, stockText, freightTip } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const product = ref(null)
const settings = ref(null)
const loading = ref(true)
const unavailable = ref(false)

const quantity = ref(1)
const selectedSpec = ref('')

const images = computed(() => {
  if (!product.value) return []
  const arr = parseImages(product.value.images)
  if (arr.length) return arr
  return parseImages(product.value.coverImage).length
    ? parseImages(product.value.coverImage)
    : product.value.coverImage
      ? [product.value.coverImage]
      : []
})

const specOptions = computed(() => parseSpecOptions(product.value?.specOptions))
const needSpec = computed(() => Number(product.value?.specType ?? 0) !== 0 && specOptions.value.length > 0)
const maxQuantity = computed(() => Math.min(Number(product.value?.stock || 0), 99))
const soldOut = computed(() => Number(product.value?.stock || 0) <= 0)

async function load() {
  loading.value = true
  try {
    const data = await getProduct(route.params.id)
    if (!data || (data.status !== undefined && Number(data.status) === 0)) {
      unavailable.value = true
    } else {
      product.value = data
      restoreSelection()
    }
  } catch (e) {
    unavailable.value = true
  } finally {
    loading.value = false
  }
}

async function loadSettings() {
  try {
    settings.value = await getPublicSettings()
  } catch (e) {
    settings.value = null
  }
}

// 从详情页返回时保留已选规格与数量
function restoreSelection() {
  try {
    const saved = JSON.parse(sessionStorage.getItem(`spec_${route.params.id}`) || 'null')
    if (saved) {
      selectedSpec.value = saved.specText || ''
      quantity.value = Math.max(1, Number(saved.quantity) || 1)
    }
  } catch (e) {
    // 忽略缓存异常
  }
}

function saveSelection() {
  if (!product.value) return
  sessionStorage.setItem(
    `spec_${product.value.id}`,
    JSON.stringify({ specText: selectedSpec.value, quantity: quantity.value })
  )
}

watch([selectedSpec, quantity], saveSelection)

function buyNow() {
  if (!product.value || soldOut.value) {
    showToast('商品已售罄')
    return
  }
  if (needSpec.value && !selectedSpec.value) {
    showToast('请选择规格')
    return
  }
  const query = {
    productId: product.value.id,
    specText: selectedSpec.value || '',
    quantity: quantity.value
  }
  const target = { path: '/checkout', query }
  if (!userStore.isLoggedIn) {
    router.push({ path: '/login', query: { redirect: `${target.path}?${new URLSearchParams(query)}` } })
    return
  }
  router.push(target)
}

function goHome() {
  router.replace('/')
}

function showService() {
  showDialog({
    title: '联系客服',
    message: settings.value?.serviceContact || '暂未配置客服联系方式，请到店咨询',
    confirmButtonText: '知道了'
  })
}

onMounted(() => {
  load()
  loadSettings()
})
</script>

<template>
  <div class="page detail">
    <van-nav-bar title="商品详情" left-arrow fixed placeholder @click-left="router.back()" />

    <div v-if="loading" class="state-box muted">加载中...</div>

    <div v-else-if="unavailable" class="state-box">
      <van-icon name="prob-o" size="42" />
      <div class="state-text">商品已下架</div>
      <van-button round type="primary" size="small" @click="goHome">返回首页</van-button>
    </div>

    <template v-else>
      <van-swipe v-if="images.length" class="banner" :autoplay="4000" indicator-color="#1f5f4f">
        <van-swipe-item v-for="(img, index) in images" :key="index">
          <img :src="img" :alt="product.name" class="banner-img" />
        </van-swipe-item>
      </van-swipe>
      <div v-else class="banner img-ph">
        <span class="banner-ph-text">{{ (product.name || '商').slice(0, 1) }}</span>
      </div>

      <div class="card info-card">
        <div class="price-line">
          <span class="price big"><span class="price-symbol">¥</span>{{ formatPrice(product.price) }}</span>
          <span :class="['stock', stockClass(product.stock)]">{{ stockText(product.stock) }}</span>
        </div>
        <div class="name">{{ product.name }}</div>
        <div class="freight muted">运费：{{ freightTip(settings) || '以结算页为准' }}</div>
      </div>

      <div v-if="needSpec" class="card">
        <div class="section-title">选择规格</div>
        <div class="spec-list">
          <div
            v-for="opt in specOptions"
            :key="opt"
            :class="['spec-item', { active: selectedSpec === opt }]"
            @click="selectedSpec = opt"
          >
            {{ opt }}
          </div>
        </div>
      </div>

      <div class="card">
        <div class="section-title">
          <span>购买数量</span>
          <van-stepper v-model="quantity" :min="1" :max="Math.max(maxQuantity, 1)" integer />
        </div>
        <div class="muted tip">单笔最多 99 件，且不超过当前库存</div>
      </div>

      <div class="card">
        <div class="section-title">商品详情</div>
        <div class="rich-text">{{ product.description || '暂无商品描述' }}</div>
      </div>

      <div class="card plain-rows">
        <div class="row"><span>发货说明</span><span>付款确认后由店主安排发货，物流单号可在订单详情查看</span></div>
        <div class="row pressable" @click="showService">
          <span>客服</span><span class="text-btn">联系店主</span>
        </div>
      </div>

      <div class="detail-gap"></div>

      <div class="bottom-bar">
        <div class="bar-amount">
          商品小计
          <b>¥{{ formatPrice(Number(product.price) * quantity) }}</b>
        </div>
        <van-button
          type="primary"
          round
          class="buy-btn"
          :disabled="soldOut"
          @click="buyNow"
        >
          {{ soldOut ? '已售罄' : '立即购买' }}
        </van-button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.detail {
  padding-bottom: calc(78px + env(safe-area-inset-bottom));
}

.banner {
  width: 100%;
  aspect-ratio: 1 / 1;
  background: #eff1f0;
}

.banner-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.banner-ph-text {
  font-size: 64px;
  color: #c3cbc7;
}

.info-card {
  margin-top: -14px;
  position: relative;
  border-radius: 14px 14px 12px 12px;
}

.price-line {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.price.big {
  font-size: 24px;
}

.stock {
  font-size: 12px;
}

.name {
  margin-top: 8px;
  font-size: 16px;
  line-height: 1.5;
  font-weight: 500;
}

.freight {
  margin-top: 6px;
  font-size: 12px;
}

.spec-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.spec-item {
  padding: 6px 14px;
  border-radius: 14px;
  border: 1px solid var(--line);
  background: #fafbfa;
  font-size: 13px;
  color: #4a5450;
}

.spec-item.active {
  border-color: var(--brand);
  background: var(--brand-soft);
  color: var(--brand);
}

.tip {
  font-size: 12px;
}

.plain-rows .row {
  border-top: 1px solid var(--line);
  padding: 10px 0;
}

.plain-rows .row:first-child {
  border-top: none;
}

.detail-gap {
  height: 20px;
}

.buy-btn {
  width: 132px;
}

.state-box {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  padding: 120px 24px;
  color: var(--muted);
}

.state-text {
  color: var(--text);
  font-size: 16px;
}
</style>
