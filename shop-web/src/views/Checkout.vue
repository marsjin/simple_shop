<template>
  <div class="checkout-page">
    <van-nav-bar title="确认订单" left-arrow fixed placeholder @click-left="router.back()" />

    <div v-if="loading" class="loading">
      <van-loading size="24px" vertical>加载中...</van-loading>
    </div>

    <template v-else>
      <div class="panel address" @click="openAddress">
        <template v-if="selectedAddress">
          <div class="address-main">
            <div class="receiver">
              {{ selectedAddress.receiverName }}
              <span class="phone">{{ selectedAddress.receiverPhone }}</span>
            </div>
            <div class="address-detail">
              {{ selectedAddress.province }}{{ selectedAddress.city }}{{ selectedAddress.district }}{{ selectedAddress.detail }}
            </div>
          </div>
          <van-icon name="arrow" class="arrow" />
        </template>
        <template v-else>
          <div class="no-address">
            <van-icon name="location-o" />
            <span>请先添加收货地址</span>
          </div>
          <van-icon name="arrow" class="arrow" />
        </template>
      </div>

      <div class="panel">
        <div class="panel-title">商品清单</div>
        <div v-for="item in items" :key="item.skuId" class="goods-item">
          <img :src="item.coverImage" :alt="item.productName" class="goods-img" />
          <div class="goods-main">
            <div class="goods-name">{{ item.productName }}</div>
            <div class="goods-spec">{{ item.specText || '默认规格' }}</div>
            <div v-if="!item.available" class="stock-error">
              库存不足，仅剩 {{ item.stock }} 件
            </div>
            <div class="goods-bottom">
              <span class="goods-price">¥{{ formatPrice(item.price) }}</span>
              <span class="goods-qty">×{{ item.quantity }}</span>
            </div>
          </div>
          <div class="goods-subtotal">¥{{ formatPrice(item.subtotal) }}</div>
        </div>
      </div>

      <div class="panel">
        <van-field
          v-model="remark"
          label="订单备注"
          type="textarea"
          rows="2"
          maxlength="100"
          show-word-limit
          placeholder="选填，可备注发货要求"
        />
      </div>

      <div class="panel amount">
        <van-cell title="商品金额" :value="`¥${formatPrice(preview.goodsAmount)}`" />
        <van-cell title="运费" :value="`¥${formatPrice(preview.freightAmount)}`" />
        <van-cell title="应付金额" :value="`¥${formatPrice(preview.payAmount)}`" class="pay-cell" />
      </div>

      <div v-if="!preview.available" class="stock-tip">
        部分商品库存不足，请返回购物车调整数量后再结算
      </div>
    </template>

    <div class="submit-bar">
      <div class="submit-total">
        应付：<span class="amount">¥{{ formatPrice(preview.payAmount) }}</span>
      </div>
      <van-button
        type="primary"
        round
        class="submit-btn"
        :loading="submitting"
        :disabled="loading || !selectedAddress || !preview.available || !items.length"
        @click="handleSubmit"
      >
        提交订单
      </van-button>
    </div>

    <van-popup v-model:show="addressPopup" position="bottom" round>
      <div class="popup-head">
        <span>选择收货地址</span>
        <van-button size="mini" type="primary" plain @click="goAddresses">管理地址</van-button>
      </div>
      <div class="address-list">
        <div
          v-for="address in addresses"
          :key="address.id"
          :class="['address-option', { active: selectedAddress && selectedAddress.id === address.id }]"
          @click="selectAddress(address)"
        >
          <div class="receiver">
            {{ address.receiverName }}
            <span class="phone">{{ address.receiverPhone }}</span>
            <van-tag v-if="Number(address.isDefault) === 1" type="primary" size="mini">默认</van-tag>
          </div>
          <div class="address-detail">
            {{ address.province }}{{ address.city }}{{ address.district }}{{ address.detail }}
          </div>
        </div>
        <van-empty v-if="!addresses.length" description="暂无收货地址" />
      </div>
    </van-popup>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getAddresses } from '@/api/address'
import { createOrder, previewOrder } from '@/api/order'
import { getProduct } from '@/api/product'
import { formatPrice } from '@/utils/format'

const route = useRoute()
const router = useRouter()

const loading = ref(true)
const submitting = ref(false)
const addresses = ref([])
const selectedAddress = ref(null)
const addressPopup = ref(false)
const remark = ref('')
const items = ref([])
const preview = reactive({
  goodsAmount: 0,
  freightAmount: 0,
  payAmount: 0,
  available: false
})

const cartItemIds = computed(() =>
  route.query.cartItemIds
    ? String(route.query.cartItemIds)
        .split(',')
        .map((id) => Number(id))
        .filter((id) => id > 0)
    : []
)
const directSkuId = ref(Number(route.query.skuId) || 0)
const directQuantity = ref(Number(route.query.quantity) || 1)

function buildPayload() {
  if (cartItemIds.value.length) {
    return { cartItemIds: cartItemIds.value }
  }
  return { items: [{ skuId: directSkuId.value, quantity: directQuantity.value }] }
}

async function loadAddresses() {
  try {
    const data = await getAddresses()
    addresses.value = Array.isArray(data) ? data : data?.list || []
    selectedAddress.value =
      addresses.value.find((address) => Number(address.isDefault) === 1) || addresses.value[0] || null
  } catch (e) {
    addresses.value = []
    selectedAddress.value = null
  }
}

async function loadPreview() {
  if (!cartItemIds.value.length) {
    if (!directSkuId.value && route.query.productId) {
      const product = await getProduct(route.query.productId)
      const first = (product?.skus || []).find((sku) => Number(sku.stock) > 0) || product?.skus?.[0]
      if (first) directSkuId.value = first.id
    }
    if (!directSkuId.value) {
      showToast('商品信息已失效，请重新选择')
      router.replace('/')
      return
    }
  }
  const data = await previewOrder(buildPayload())
  items.value = data?.items || []
  preview.goodsAmount = Number(data?.goodsAmount) || 0
  preview.freightAmount = Number(data?.freightAmount) || 0
  preview.payAmount = Number(data?.payAmount) || 0
  preview.available = Boolean(data?.available)
}

function openAddress() {
  if (!addresses.value.length) {
    goAddresses()
    return
  }
  addressPopup.value = true
}

function selectAddress(address) {
  selectedAddress.value = address
  addressPopup.value = false
}

function goAddresses() {
  router.push({ path: '/addresses', query: { from: 'checkout' } })
}

async function handleSubmit() {
  if (!selectedAddress.value) {
    showToast('请选择收货地址')
    return
  }
  if (!preview.available) {
    showToast('部分商品库存不足，无法提交')
    return
  }
  submitting.value = true
  try {
    const data = await createOrder({
      ...buildPayload(),
      addressId: selectedAddress.value.id,
      remark: remark.value
    })
    showToast('下单成功')
    router.replace(`/order/${data.orderNo}`)
  } catch (e) {
    // 错误提示由请求拦截器统一处理，库存不足会指明商品
    await loadPreview().catch(() => {})
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  loading.value = true
  try {
    await loadAddresses()
    await loadPreview()
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
.checkout-page {
  min-height: 100vh;
  background: #f4f5f7;
  padding-bottom: 90px;
}

.loading {
  padding-top: 80px;
  display: flex;
  justify-content: center;
}

.panel {
  background: #fff;
  margin-top: 10px;
  padding: 12px 14px;
}

.address {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 0;
}

.address-main {
  flex: 1;
  min-width: 0;
}

.receiver {
  font-size: 15px;
  font-weight: 600;
  color: #26211c;
  display: flex;
  align-items: center;
  gap: 8px;
}

.phone {
  font-weight: 400;
  color: #6d7772;
}

.address-detail {
  margin-top: 4px;
  font-size: 13px;
  color: #6d7772;
  line-height: 1.5;
}

.arrow {
  color: #a5ada8;
}

.no-address {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--brand, #1f5f4f);
  font-size: 14px;
}

.panel-title {
  font-size: 14px;
  font-weight: 600;
  margin-bottom: 10px;
}

.goods-item {
  display: flex;
  gap: 10px;
  padding: 10px 0;
  border-bottom: 1px solid #f0f2f1;
}

.goods-item:last-child {
  border-bottom: none;
}

.goods-img {
  width: 70px;
  height: 70px;
  border-radius: 8px;
  object-fit: cover;
  background: #f0f2f1;
  flex: none;
}

.goods-main {
  flex: 1;
  min-width: 0;
}

.goods-name {
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
  color: #26211c;
}

.goods-spec {
  margin-top: 4px;
  font-size: 12px;
  color: #8a9490;
}

.stock-error {
  margin-top: 4px;
  font-size: 12px;
  color: #c0392b;
}

.goods-bottom {
  margin-top: 8px;
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: #6d7772;
}

.goods-price {
  color: var(--brand, #1f5f4f);
  font-weight: 600;
}

.goods-subtotal {
  font-size: 14px;
  font-weight: 700;
  color: #26211c;
  align-self: flex-end;
}

.pay-cell :deep(.van-cell__value) {
  color: #c0392b;
  font-weight: 700;
  font-size: 16px;
}

.stock-tip {
  margin: 10px 14px 0;
  padding: 10px 12px;
  background: #fdf0ef;
  color: #c0392b;
  border-radius: 8px;
  font-size: 13px;
}

.submit-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 0;
  z-index: 20;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px calc(10px + env(safe-area-inset-bottom));
  background: #fff;
  border-top: 1px solid #ebedec;
}

.submit-total {
  font-size: 14px;
  color: #4a544f;
}

.submit-total .amount {
  color: #c0392b;
  font-size: 20px;
  font-weight: 700;
}

.submit-btn {
  min-width: 130px;
  height: 42px;
  background: var(--brand, #1f5f4f);
  border-color: var(--brand, #1f5f4f);
}

.popup-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 16px 8px;
  font-size: 15px;
  font-weight: 600;
}

.address-list {
  max-height: 60vh;
  overflow-y: auto;
  padding: 0 16px 20px;
}

.address-option {
  border: 1px solid #e6e9e7;
  border-radius: 8px;
  padding: 12px;
  margin-top: 10px;
}

.address-option.active {
  border-color: var(--brand, #1f5f4f);
  background: #f2f8f5;
}
</style>
