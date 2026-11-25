<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getProduct } from '@/api/product'
import { getPublicSettings } from '@/api/setting'
import { getAddresses } from '@/api/address'
import { createOrder } from '@/api/order'
import AddressPicker from '@/components/AddressPicker.vue'
import { calcFreight, formatPrice, parseImages } from '@/utils/format'

const route = useRoute()
const router = useRouter()

const productId = Number(route.query.productId)
const specText = typeof route.query.specText === 'string' ? route.query.specText : ''
const quantity = Math.max(1, Number(route.query.quantity) || 1)

const product = ref(null)
const settings = ref(null)
const addresses = ref([])
const selectedAddress = ref(null)
const remark = ref('')
const submitting = ref(false)
const showPicker = ref(false)
const loading = ref(true)

const goodsAmount = computed(() => Number(product.value?.price || 0) * quantity)
const freight = computed(() => calcFreight(settings.value, goodsAmount.value))
const payAmount = computed(() => goodsAmount.value + freight.value)
const cover = computed(() => (product.value ? parseImages(product.value.coverImage || product.value.images)[0] || '' : ''))
const addressFull = computed(() => {
  const a = selectedAddress.value
  return a ? `${a.province}${a.city}${a.district} ${a.detail}` : ''
})

async function loadAll() {
  loading.value = true
  try {
    const [productData, settingsData, addressData] = await Promise.all([
      getProduct(productId),
      getPublicSettings().catch(() => null),
      getAddresses().catch(() => [])
    ])
    if (!productData || (productData.status !== undefined && Number(productData.status) === 0)) {
      showToast('商品已下架')
      router.replace('/')
      return
    }
    product.value = productData
    settings.value = settingsData
    const rows = Array.isArray(addressData) ? addressData : addressData?.list || []
    addresses.value = rows
    selectedAddress.value = rows.find((a) => Number(a.isDefault) === 1) || rows[0] || null
  } catch (e) {
    router.replace('/')
  } finally {
    loading.value = false
  }
}

function addAddress() {
  router.push({ path: '/address/edit', query: { redirect: route.fullPath } })
}

function editAddress() {
  if (!selectedAddress.value) return addAddress()
  router.push({
    path: `/address/edit/${selectedAddress.value.id}`,
    query: { redirect: route.fullPath }
  })
}

function onAddressSelect(item) {
  selectedAddress.value = item
}

async function submit() {
  if (!selectedAddress.value) {
    showToast('请先添加收货地址')
    return
  }
  if (!productId || !quantity) {
    showToast('商品信息有误，请返回重新选择')
    return
  }
  submitting.value = true
  try {
    const data = await createOrder({
      productId,
      quantity,
      specText,
      addressId: selectedAddress.value.id,
      remark: remark.value.trim()
    })
    const orderNo = data?.orderNo || data?.order?.orderNo
    if (!orderNo) {
      showToast('下单失败，请重试')
      return
    }
    router.replace(`/pay/${orderNo}`)
  } catch (e) {
    // 库存不足等错误由请求层 Toast 展示后端 msg，停留本页
  } finally {
    submitting.value = false
  }
}

onMounted(loadAll)
</script>

<template>
  <div class="page checkout">
    <van-nav-bar title="确认订单" left-arrow fixed placeholder @click-left="router.back()" />

    <div v-if="loading" class="loading muted">加载中...</div>

    <template v-else>
      <div class="card address-card pressable" @click="showPicker = true">
        <template v-if="selectedAddress">
          <div class="addr-line">
            <span class="receiver">{{ selectedAddress.receiverName }}</span>
            <span class="muted">{{ selectedAddress.receiverPhone }}</span>
            <van-tag v-if="Number(selectedAddress.isDefault) === 1" type="primary" plain>默认</van-tag>
          </div>
          <div class="addr-detail">{{ addressFull }}</div>
          <van-icon name="arrow" class="addr-arrow" />
        </template>
        <template v-else>
          <div class="addr-empty">
            <van-icon name="add-o" />
            <span>新增收货地址</span>
          </div>
        </template>
      </div>

      <div class="card product-card">
        <div class="thumb">
          <img v-if="cover" :src="cover" :alt="product.name" />
          <div v-else class="img-ph thumb-ph">{{ (product.name || '商').slice(0, 1) }}</div>
        </div>
        <div class="p-info">
          <div class="p-name">{{ product.name }}</div>
          <div class="p-spec muted">{{ specText || '默认规格' }}</div>
          <div class="p-price">
            <span class="price">¥{{ formatPrice(product.price) }}</span>
            <span class="muted">× {{ quantity }}</span>
          </div>
        </div>
      </div>

      <div class="card">
        <div class="row"><span>商品小计</span><span>¥{{ formatPrice(goodsAmount) }}</span></div>
        <div class="row"><span>运费</span><span>{{ freight > 0 ? `¥${formatPrice(freight)}` : '包邮' }}</span></div>
        <div class="divider"></div>
        <div class="row total"><span>应付合计</span><span class="price">¥{{ formatPrice(payAmount) }}</span></div>
        <div class="muted fee-tip">运费按店铺规则预计算，最终以下单结果为准</div>
      </div>

      <div class="card">
        <div class="section-title">订单备注</div>
        <van-field
          v-model="remark"
          type="textarea"
          rows="3"
          maxlength="100"
          show-word-limit
          placeholder="选填，最多 100 字"
          class="remark-field"
        />
      </div>

      <div class="bottom-bar">
        <div class="bar-amount">
          应付
          <b>¥{{ formatPrice(payAmount) }}</b>
        </div>
        <van-button type="primary" round class="submit-btn" :loading="submitting" @click="submit">
          提交订单
        </van-button>
      </div>

      <AddressPicker
        v-model:show="showPicker"
        :selected-id="selectedAddress?.id || ''"
        @select="onAddressSelect"
      />
    </template>
  </div>
</template>

<style scoped>
.checkout {
  padding-bottom: calc(84px + env(safe-area-inset-bottom));
}

.loading {
  padding: 80px 0;
  text-align: center;
}

.address-card {
  position: relative;
  padding-right: 30px;
}

.addr-line {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
}

.receiver {
  font-weight: 600;
}

.addr-detail {
  margin-top: 6px;
  font-size: 13px;
  line-height: 1.5;
  color: #4a5450;
}

.addr-arrow {
  position: absolute;
  right: 14px;
  top: 50%;
  transform: translateY(-50%);
  color: var(--muted);
}

.addr-empty {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--brand);
  font-size: 14px;
}

.product-card {
  display: flex;
  gap: 12px;
}

.thumb {
  width: 78px;
  height: 78px;
  flex: none;
  border-radius: 8px;
  overflow: hidden;
  background: #eff1f0;
}

.thumb img,
.thumb-ph {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
}

.p-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.p-name {
  font-size: 14px;
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.p-spec {
  font-size: 12px;
}

.p-price {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 13px;
}

.total {
  align-items: center;
}

.total .price {
  font-size: 17px;
}

.fee-tip {
  margin-top: 4px;
  font-size: 11px;
}

.remark-field {
  padding: 0;
  background: #fafbfa;
  border-radius: 8px;
}

.submit-btn {
  width: 136px;
}
</style>
