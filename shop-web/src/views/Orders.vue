<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showDialog, showToast } from 'vant'
import { getOrders, cancelOrder, applyCancel, confirmOrder } from '@/api/order'
import OrderAddressPopup from '@/components/OrderAddressPopup.vue'
import { copyText, formatPrice, formatTime, statusText } from '@/utils/format'

const router = useRouter()
const PAGE_SIZE = 10

const tabs = [
  { label: '全部', value: '' },
  { label: '待付款', value: '0' },
  { label: '待确认收款', value: '1' },
  { label: '待发货', value: '2' },
  { label: '已发货', value: '3' },
  { label: '已完成', value: '4' }
]

const activeStatus = ref('')
const list = ref([])
const page = ref(1)
const loading = ref(false)
const finished = ref(false)
const refreshing = ref(false)
const showAddress = ref(false)
const addressOrderNo = ref('')

function itemsOf(order) {
  return order.items || order.orderItems || []
}

function totalQuantity(order) {
  return itemsOf(order).reduce((sum, item) => sum + Number(item.quantity || 0), 0)
}

async function fetchPage() {
  const data = await getOrders({
    status: activeStatus.value === '' ? undefined : activeStatus.value,
    page: page.value,
    size: PAGE_SIZE
  })
  const rows = Array.isArray(data) ? data : data?.list || data?.records || data?.rows || []
  const total = typeof data?.total === 'number' ? data.total : null
  list.value.push(...rows)
  page.value += 1
  if (!rows.length || rows.length < PAGE_SIZE || (total !== null && list.value.length >= total)) {
    finished.value = true
  }
}

function onLoad() {
  if (refreshing.value) return
  fetchPage()
    .catch(() => {
      finished.value = true
    })
    .finally(() => {
      loading.value = false
    })
}

async function onRefresh() {
  reset()
  try {
    await fetchPage()
  } catch (e) {
    finished.value = true
  } finally {
    loading.value = false
    refreshing.value = false
  }
}

function reset() {
  list.value = []
  page.value = 1
  finished.value = false
}

function reload() {
  reset()
  loading.value = true
  fetchPage()
    .catch(() => {
      finished.value = true
    })
    .finally(() => {
      loading.value = false
    })
}

function onTabChange() {
  reload()
}

function goDetail(order) {
  router.push(`/order/${order.orderNo}`)
}

function goPay(order) {
  router.push(`/pay/${order.orderNo}`)
}

function buyAgain(order) {
  const item = itemsOf(order)[0]
  if (item?.productId) router.push(`/product/${item.productId}`)
  else router.push('/')
}

function editAddress(order) {
  addressOrderNo.value = order.orderNo
  showAddress.value = true
}

async function doCancel(order) {
  if (Number(order.status) === 2) {
    try {
      await showConfirmDialog({
        title: '申请取消',
        message: '提交后需店主确认；店主同意后会取消订单并将已付金额线下退回。确定提交申请吗？',
        confirmButtonText: '提交申请',
        cancelButtonText: '再想想'
      })
    } catch (e) {
      return
    }
    try {
      await applyCancel(order.orderNo, { reason: '用户申请取消' })
      showToast('已提交取消申请')
      reload()
    } catch (e) {
      // 错误提示已由请求层处理
    }
    return
  }
  try {
    await showConfirmDialog({
      title: '取消订单',
      message:
        Number(order.status) === 1
          ? '订单已提交付款凭证，取消后若已转账请联系店主退款，确定继续吗？'
          : '取消后库存将释放，确定取消这笔订单吗？',
      confirmButtonText: '确定取消',
      cancelButtonText: '再想想'
    })
  } catch (e) {
    return
  }
  try {
    await cancelOrder(order.orderNo, { reason: '用户取消' })
    showToast('订单已取消')
    reload()
  } catch (e) {
    // 错误提示已由请求层处理
  }
}

async function doConfirmReceive(order) {
  try {
    await showConfirmDialog({
      title: '确认收货',
      message: '请确认已收到商品，确认后订单将完成。',
      confirmButtonText: '确认收货'
    })
  } catch (e) {
    return
  }
  try {
    await confirmOrder(order.orderNo)
    showToast('已确认收货')
    reload()
  } catch (e) {
    // 错误提示已由请求层处理
  }
}

async function viewLogistics(order) {
  const company = order.trackingCompany || '暂无物流公司'
  const no = order.trackingNo || '暂无物流单号'
  try {
    await showDialog({
      title: '物流信息',
      message: `物流公司：${company}\n物流单号：${no}`,
      confirmButtonText: '复制单号',
      showCancelButton: false
    })
    if (order.trackingNo) {
      await copyText(order.trackingNo)
      showToast('已复制')
    }
  } catch (e) {
    // 关闭弹窗
  }
}
</script>

<template>
  <div class="page page--tabbar orders">
    <div class="page-head">我的订单</div>

    <van-tabs v-model:active="activeStatus" sticky :line-width="20" @change="onTabChange">
      <van-tab v-for="tab in tabs" :key="tab.value" :name="tab.value" :title="tab.label" />
    </van-tabs>

    <van-pull-refresh v-model="refreshing" @refresh="onRefresh">
      <van-list
        v-model:loading="loading"
        :finished="finished"
        :finished-text="list.length ? '没有更多了' : ''"
        @load="onLoad"
      >
        <div v-if="list.length" class="list">
          <div v-for="order in list" :key="order.orderNo" class="order-card" @click="goDetail(order)">
            <div class="oc-head">
              <span class="muted">{{ formatTime(order.createdAt) }}</span>
              <span class="status">{{ statusText(order.status) }}</span>
            </div>

            <div class="oc-items">
              <div v-for="(item, index) in itemsOf(order)" :key="index" class="oc-item">
                <div class="thumb">
                  <img v-if="item.productImage" :src="item.productImage" :alt="item.productName" />
                  <div v-else class="img-ph thumb-ph">{{ (item.productName || '商').slice(0, 1) }}</div>
                </div>
                <div class="oc-info">
                  <div class="oc-name">{{ item.productName }}</div>
                  <div class="oc-spec muted">{{ item.specText || '默认规格' }}</div>
                </div>
                <div class="oc-price">
                  <div>¥{{ formatPrice(item.price) }}</div>
                  <div class="muted">× {{ item.quantity }}</div>
                </div>
              </div>
            </div>

            <div class="oc-total">
              共 {{ totalQuantity(order) }} 件，合计
              <span class="price">¥{{ formatPrice(order.payAmount) }}</span>
            </div>

            <div class="oc-actions" @click.stop>
              <van-button
                v-if="Number(order.status) === 0"
                size="small"
                round
                plain
                @click="doCancel(order)"
              >
                取消订单
              </van-button>
              <van-button
                v-if="[0, 1, 2].includes(Number(order.status))"
                size="small"
                round
                plain
                @click="editAddress(order)"
              >
                修改地址
              </van-button>
              <van-button
                v-if="Number(order.status) === 3"
                size="small"
                round
                plain
                @click="viewLogistics(order)"
              >
                查看物流
              </van-button>
              <van-button
                v-if="Number(order.status) === 1"
                size="small"
                round
                plain
                @click="doCancel(order)"
              >
                取消订单
              </van-button>
              <van-button
                v-if="Number(order.status) === 2 && !order.cancelRequestedAt"
                size="small"
                round
                plain
                @click="doCancel(order)"
              >
                申请取消
              </van-button>
              <van-tag
                v-if="Number(order.status) === 2 && order.cancelRequestedAt"
                plain
                type="warning"
              >
                已申请取消
              </van-tag>
              <van-button
                v-if="Number(order.status) === 3"
                size="small"
                round
                type="primary"
                @click="doConfirmReceive(order)"
              >
                确认收货
              </van-button>
              <van-button
                v-if="[4, 5].includes(Number(order.status))"
                size="small"
                round
                type="primary"
                @click="buyAgain(order)"
              >
                再次购买
              </van-button>
              <van-button
                v-if="Number(order.status) === 0"
                size="small"
                round
                type="primary"
                @click="goPay(order)"
              >
                去支付
              </van-button>
            </div>
          </div>
        </div>

        <div v-else-if="finished && !loading" class="empty-wrap">
          <van-icon name="orders-o" size="42" />
          <span>还没有订单</span>
          <van-button size="small" round type="primary" @click="router.push('/')">去逛逛</van-button>
        </div>
      </van-list>
    </van-pull-refresh>

    <OrderAddressPopup v-model:show="showAddress" :order-no="addressOrderNo" @updated="reload" />
  </div>
</template>

<style scoped>
.orders {
  background: #fff;
}

.page-head {
  padding: calc(14px + env(safe-area-inset-top)) 16px 10px;
  font-size: 19px;
  font-weight: 600;
}

.list {
  padding: 10px 12px 16px;
}

.order-card {
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 12px;
  margin-bottom: 10px;
}

.oc-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  margin-bottom: 10px;
}

.oc-head .status {
  color: var(--brand);
  font-weight: 600;
}

.oc-item {
  display: flex;
  gap: 10px;
  margin-bottom: 10px;
}

.thumb {
  width: 62px;
  height: 62px;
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
  font-size: 20px;
}

.oc-info {
  flex: 1;
  min-width: 0;
}

.oc-name {
  font-size: 13px;
  line-height: 1.45;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.oc-spec {
  margin-top: 4px;
  font-size: 12px;
}

.oc-price {
  flex: none;
  text-align: right;
  font-size: 13px;
}

.oc-total {
  text-align: right;
  font-size: 12px;
  color: var(--muted);
  padding-top: 6px;
  border-top: 1px solid var(--line);
}

.oc-total .price {
  font-size: 15px;
  margin-left: 4px;
}

.oc-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 10px;
}

.empty-wrap {
  padding: 80px 0 40px;
}
</style>
