<template>
  <div class="product-page">
    <van-nav-bar title="商品详情" left-arrow fixed placeholder @click-left="router.back()" />

    <div v-if="product" class="content">
      <van-swipe class="gallery" :autoplay="4000" indicator-color="#fff">
        <van-swipe-item v-for="(img, index) in images" :key="index">
          <img :src="img" :alt="product.name" class="gallery-img" />
        </van-swipe-item>
      </van-swipe>

      <div class="panel">
        <div class="price-row">
          <div class="price">
            <span class="symbol">¥</span>
            <span class="amount">{{ formatPrice(currentPrice) }}</span>
          </div>
          <div class="sales">已售 {{ product.sales || 0 }}</div>
        </div>
        <h1 class="name">{{ product.name }}</h1>
      </div>

      <div class="panel">
        <div v-if="needSpec" class="spec-block">
          <div class="block-title">选择规格</div>
          <div class="spec-options">
            <button
              v-for="sku in product.skus"
              :key="sku.id"
              :class="['spec-option', { active: currentSku && currentSku.id === sku.id }]"
              :disabled="Number(sku.stock) <= 0"
              @click="selectSku(sku)"
            >
              {{ sku.specText || '默认规格' }}
              <span v-if="Number(sku.stock) <= 0" class="sold-out">售罄</span>
            </button>
          </div>
        </div>
        <van-cell title="库存" :value="stockText" />
        <van-cell title="数量">
          <template #value>
            <van-stepper
              v-model="quantity"
              :min="1"
              :max="Math.max(currentStock, 1)"
              :disabled="currentStock <= 0"
              integer
            />
          </template>
        </van-cell>
      </div>

      <div class="panel">
        <button class="consult-btn" type="button" @click="goChat">
          咨询客服（问库存 / 规格）
        </button>
      </div>

      <div v-if="product.description" class="panel">
        <div class="block-title">商品详情</div>
        <div class="description">{{ product.description }}</div>
      </div>
    </div>

    <van-loading v-else class="loading" size="24px" vertical>加载中...</van-loading>

    <div class="action-bar">
      <van-button
        class="cart-btn"
        type="default"
        round
        :disabled="!canBuy"
        @click="handleAddCart"
      >
        加入购物车
      </van-button>
      <van-button
        class="buy-btn"
        type="primary"
        round
        :disabled="!canBuy"
        @click="handleBuyNow"
      >
        {{ currentStock <= 0 ? '已售罄' : '立即购买' }}
      </van-button>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getProduct } from '@/api/product'
import { addToCart } from '@/api/cart'
import { useUserStore } from '@/stores/user'
import { formatPrice } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const product = ref(null)
const currentSkuId = ref(null)
const quantity = ref(1)

const images = computed(() => {
  if (!product.value) return []
  const list = Array.isArray(product.value.images) ? product.value.images.filter(Boolean) : []
  if (list.length) return list
  return product.value.coverImage ? [product.value.coverImage] : []
})

const needSpec = computed(() =>
  (product.value?.skus || []).some((sku) => String(sku.specText || '').trim() !== '')
)

const currentSku = computed(() => {
  const skus = product.value?.skus || []
  return skus.find((sku) => sku.id === currentSkuId.value) || null
})

const currentPrice = computed(() => {
  if (currentSku.value) return Number(currentSku.value.price)
  return Number(product.value?.price || 0)
})

const currentStock = computed(() => Number(currentSku.value?.stock || 0))

const canBuy = computed(() => Boolean(currentSku.value) && currentStock.value > 0)

const stockText = computed(() => {
  if (!currentSku.value) return '请选择规格'
  return currentStock.value > 0 ? `${currentStock.value} 件` : '已售罄'
})

function selectSku(sku) {
  if (Number(sku.stock) <= 0) {
    showToast('该规格已售罄')
    return
  }
  currentSkuId.value = sku.id
  if (quantity.value > Number(sku.stock)) {
    quantity.value = Number(sku.stock)
  }
}

async function loadProduct() {
  try {
    const data = await getProduct(route.params.id)
    product.value = data
    const skus = data?.skus || []
    const cached = Number(sessionStorage.getItem(`selectedSku_${data.id}`))
    const preferred = skus.find((sku) => sku.id === cached && Number(sku.stock) > 0)
    const available = skus.find((sku) => Number(sku.stock) > 0)
    const selected = preferred || available || skus[0]
    if (selected) {
      currentSkuId.value = selected.id
    }
  } catch (e) {
    product.value = null
  }
}

function ensureLogin() {
  if (userStore.isLoggedIn) return true
  router.push({ path: '/login', query: { redirect: route.fullPath } })
  return false
}

async function handleAddCart() {
  if (!ensureLogin()) return
  if (!canBuy.value) {
    showToast('该商品暂时无法购买')
    return
  }
  try {
    await addToCart({ skuId: currentSkuId.value, quantity: quantity.value })
    showToast('已加入购物车')
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  }
}

function handleBuyNow() {
  if (!ensureLogin()) return
  if (!canBuy.value) {
    showToast('该商品暂时无法购买')
    return
  }
  router.push({
    path: '/checkout',
    query: {
      skuId: currentSkuId.value,
      quantity: quantity.value
    }
  })
}

function goChat() {
  router.push({ path: '/chat', query: { productId: String(product.value?.id || '') } })
}

onMounted(loadProduct)
</script>

<style scoped>
.product-page {
  min-height: 100vh;
  background: #f4f5f7;
  padding-bottom: 72px;
}

.gallery {
  height: 320px;
  background: #fff;
}

.gallery-img {
  width: 100%;
  height: 320px;
  object-fit: cover;
}

.panel {
  background: #fff;
  margin-top: 10px;
  padding: 14px 16px;
}

.price-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.price {
  color: var(--brand, #1f5f4f);
  font-weight: 700;
}

.price .symbol {
  font-size: 14px;
}

.price .amount {
  font-size: 26px;
}

.sales {
  font-size: 12px;
  color: #8a9490;
}

.name {
  margin-top: 8px;
  font-size: 17px;
  line-height: 1.45;
  font-weight: 600;
  color: #26211c;
}

.block-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 10px;
}

.spec-options {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 10px;
}

.spec-option {
  border: 1px solid #d9dedb;
  background: #f8faf9;
  color: #3c4642;
  padding: 6px 14px;
  border-radius: 16px;
  font-size: 13px;
  cursor: pointer;
}

.spec-option.active {
  border-color: var(--brand, #1f5f4f);
  background: #e7f2ed;
  color: var(--brand, #1f5f4f);
  font-weight: 600;
}

.spec-option:disabled {
  color: #b7bdb9;
  background: #f1f2f1;
  cursor: not-allowed;
}

.sold-out {
  margin-left: 4px;
  font-size: 11px;
}

.consult-btn {
  width: 100%;
  padding: 10px;
  border: 1px solid var(--brand, #1f5f4f);
  border-radius: 8px;
  background: var(--brand-soft, #e7f2ed);
  color: var(--brand, #1f5f4f);
  font-size: 14px;
  cursor: pointer;
}

.description {
  font-size: 14px;
  line-height: 1.8;
  color: #4a544f;
  word-break: break-word;
  white-space: pre-wrap;
}

.loading {
  margin-top: 80px;
}

.action-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 20;
  display: flex;
  gap: 10px;
  padding: 10px 14px calc(10px + env(safe-area-inset-bottom));
  background: #fff;
  border-top: 1px solid #ebedec;
}

.action-bar .van-button {
  flex: 1;
  height: 42px;
}

.cart-btn {
  border-color: var(--brand, #1f5f4f);
  color: var(--brand, #1f5f4f);
}

.buy-btn {
  background: var(--brand, #1f5f4f);
  border-color: var(--brand, #1f5f4f);
}
</style>
