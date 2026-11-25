<template>
  <div class="cart-page">
    <van-nav-bar title="购物车" fixed placeholder left-arrow @click-left="router.back()" />

    <div v-if="loading" class="loading">
      <van-loading size="24px" vertical>加载中...</van-loading>
    </div>

    <template v-else>
      <van-empty v-if="!items.length" description="购物车还是空的">
        <van-button round type="primary" class="empty-btn" @click="router.replace('/')">
          去逛逛
        </van-button>
      </van-empty>

      <div v-else class="list">
        <div v-for="item in items" :key="item.id" :class="['cart-item', { disabled: !item.available }]">
          <van-checkbox
            v-model="item.checked"
            :disabled="!item.available"
            shape="round"
            class="item-check"
            @change="syncChecked(item)"
          />
          <img :src="item.coverImage" :alt="item.productName" class="item-img" @click="goProduct(item)" />
          <div class="item-main">
            <div class="item-name" @click="goProduct(item)">{{ item.productName }}</div>
            <div class="item-spec">
              <van-tag v-if="item.specText" plain type="primary">{{ item.specText }}</van-tag>
              <van-tag v-else plain>默认规格</van-tag>
              <span v-if="!item.available" class="invalid">已失效</span>
              <span v-else-if="item.stock <= 10" class="low">仅剩 {{ item.stock }} 件</span>
            </div>
            <div class="item-bottom">
              <div class="item-price">
                <span class="symbol">¥</span>{{ formatPrice(item.price) }}
              </div>
              <van-stepper
                v-model="item.quantity"
                :min="1"
                :max="Math.max(item.stock, 1)"
                integer
                :disabled="!item.available"
                @change="(value) => syncQuantity(item, value)"
              />
            </div>
          </div>
          <van-icon name="delete-o" class="item-delete" @click="handleRemove(item)" />
        </div>
      </div>
    </template>

    <div v-if="items.length" class="settle-bar">
      <van-checkbox v-model="allChecked" shape="round" @change="toggleAll">全选</van-checkbox>
      <div class="settle-right">
        <div class="settle-total">
          合计：<span class="amount">¥{{ formatPrice(totalAmount) }}</span>
        </div>
        <van-button
          type="primary"
          round
          class="settle-btn"
          :disabled="!selectedItems.length"
          @click="handleCheckout"
        >
          结算({{ selectedItems.length }})
        </van-button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showToast } from 'vant'
import { getCart, removeCartItem, updateCartItem } from '@/api/cart'
import { formatPrice } from '@/utils/format'

const router = useRouter()
const items = ref([])
const loading = ref(true)

const selectedItems = computed(() => items.value.filter((item) => item.checked && item.available))

const totalAmount = computed(() =>
  selectedItems.value.reduce((sum, item) => sum + Number(item.price) * Number(item.quantity), 0)
)

const allChecked = computed({
  get() {
    const available = items.value.filter((item) => item.available)
    return available.length > 0 && available.every((item) => item.checked)
  },
  set(value) {
    items.value.forEach((item) => {
      if (item.available) item.checked = value
    })
  }
})

async function loadCart() {
  loading.value = true
  try {
    const data = await getCart()
    items.value = (data?.items || []).map((item) => ({
      ...item,
      checked: Boolean(item.available) && Number(item.checked) === 1
    }))
  } catch (e) {
    items.value = []
  } finally {
    loading.value = false
  }
}

async function syncChecked(item) {
  try {
    await updateCartItem(item.id, { checked: item.checked })
  } catch (e) {
    item.checked = !item.checked
  }
}

async function syncQuantity(item, value) {
  const quantity = Number(value)
  if (!quantity || quantity < 1) return
  try {
    await updateCartItem(item.id, { quantity })
  } catch (e) {
    loadCart()
  }
}

function toggleAll(value) {
  items.value.forEach((item) => {
    if (item.available) item.checked = value
  })
  Promise.all(
    items.value
      .filter((item) => item.available)
      .map((item) => updateCartItem(item.id, { checked: item.checked }))
  ).catch(() => loadCart())
}

function goProduct(item) {
  router.push(`/product/${item.productId}`)
}

function handleRemove(item) {
  showConfirmDialog({
    title: '移除商品',
    message: `确定从购物车移除「${item.productName}」吗？`
  })
    .then(async () => {
      await removeCartItem(item.id)
      showToast('已移除')
      loadCart()
    })
    .catch(() => {})
}

function handleCheckout() {
  if (!selectedItems.value.length) {
    showToast('请选择要结算的商品')
    return
  }
  const invalid = selectedItems.value.find((item) => Number(item.stock) < Number(item.quantity))
  if (invalid) {
    showToast(`「${invalid.productName}」库存不足，请调整数量`)
    return
  }
  const ids = selectedItems.value.map((item) => item.id).join(',')
  router.push({ path: '/checkout', query: { cartItemIds: ids } })
}

onMounted(loadCart)
</script>

<style scoped>
.cart-page {
  min-height: 100vh;
  background: #f4f5f7;
  padding-bottom: 132px;
}

.loading {
  padding-top: 80px;
  display: flex;
  justify-content: center;
}

.empty-btn {
  background: var(--brand, #1f5f4f);
  border-color: var(--brand, #1f5f4f);
  padding: 0 32px;
}

.list {
  padding: 10px 12px;
}

.cart-item {
  position: relative;
  display: flex;
  gap: 10px;
  background: #fff;
  border-radius: 10px;
  padding: 12px;
  margin-bottom: 10px;
}

.cart-item.disabled {
  opacity: 0.6;
}

.item-check {
  align-self: center;
}

.item-img {
  width: 80px;
  height: 80px;
  border-radius: 8px;
  object-fit: cover;
  background: #f0f2f1;
  flex: none;
}

.item-main {
  flex: 1;
  min-width: 0;
}

.item-name {
  font-size: 14px;
  font-weight: 600;
  line-height: 1.45;
  color: #26211c;
  padding-right: 22px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.item-spec {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 6px;
  font-size: 12px;
}

.invalid {
  color: #c0392b;
}

.low {
  color: #b9770e;
}

.item-bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 10px;
}

.item-price {
  color: var(--brand, #1f5f4f);
  font-weight: 700;
  font-size: 16px;
}

.item-price .symbol {
  font-size: 12px;
  margin-right: 1px;
}

.item-delete {
  position: absolute;
  top: 10px;
  right: 10px;
  font-size: 18px;
  color: #b0b7b3;
}

.settle-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: 50px;
  z-index: 15;
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 14px;
  background: #fff;
  border-top: 1px solid #ebedec;
}

.settle-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.settle-total {
  font-size: 13px;
  color: #4a544f;
}

.settle-total .amount {
  color: #c0392b;
  font-size: 18px;
  font-weight: 700;
}

.settle-btn {
  background: var(--brand, #1f5f4f);
  border-color: var(--brand, #1f5f4f);
  min-width: 108px;
  height: 38px;
}
</style>
