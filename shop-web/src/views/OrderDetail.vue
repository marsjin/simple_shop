<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showConfirmDialog, showDialog, showToast } from 'vant'
import { getOrder, cancelOrder, applyCancel, confirmOrder, uploadProof } from '@/api/order'
import { uploadImage } from '@/api/upload'
import OrderAddressPopup from '@/components/OrderAddressPopup.vue'
import { copyText, formatPrice, formatTime, statusText } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const orderNo = String(route.params.orderNo)

const order = ref(null)
const loading = ref(true)
const uploading = ref(false)
const showAddress = ref(false)
const fileInput = ref(null)

const status = computed(() => Number(order.value?.status ?? 0))

const receiver = computed(() => {
  const o = order.value
  if (!o) return null
  const r = o.receiver || {}
  return {
    name: r.name || o.receiverName || '',
    phone: r.phone || o.receiverPhone || '',
    province: r.province || o.receiverProvince || '',
    city: r.city || o.receiverCity || '',
    district: r.district || o.receiverDistrict || '',
    detail: r.detail || o.receiverDetail || ''
  }
})

const items = computed(() => order.value?.items || order.value?.orderItems || [])

const statusHint = computed(() => {
  const map = {
    0: '请在支付截止时间前完成转账，并上传付款凭证',
    1: '已提交付款信息，等待店主确认收款',
    2: '店主已确认收款，正在安排发货',
    3: '商品已发出，请注意查收',
    4: '订单已完成，感谢您的购买',
    5: '订单已取消，库存已释放'
  }
  return map[status.value] || ''
})

const steps = computed(() => {
  const o = order.value || {}
  return [
    { text: '提交订单', desc: formatTime(o.createdAt) },
    { text: '付款待确认', desc: o.proofUploadedAt ? formatTime(o.proofUploadedAt) : '' },
    { text: '确认收款', desc: o.paidAt ? formatTime(o.paidAt) : '' },
    { text: '已发货', desc: o.shippedAt ? formatTime(o.shippedAt) : '' },
    { text: '已完成', desc: o.completedAt ? formatTime(o.completedAt) : '' }
  ]
})

const activeStep = computed(() => Math.min(status.value + 1, 5))

async function load() {
  try {
    order.value = await getOrder(orderNo)
  } catch (e) {
    showToast('订单不存在或已失效')
    router.replace('/orders')
  } finally {
    loading.value = false
  }
}

async function copy(value) {
  await copyText(value)
  showToast('已复制')
}

async function doCancel() {
  if (status.value === 2) {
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
      await applyCancel(orderNo, { reason: '用户申请取消' })
      showToast('已提交取消申请')
      load()
    } catch (e) {
      // 错误提示已由请求层处理
    }
    return
  }
  try {
    await showConfirmDialog({
      title: '取消订单',
      message:
        status.value === 1
          ? '订单已提交付款凭证，取消后若已转账请联系店主退款，确定继续吗？'
          : '取消后库存将释放，确定取消这笔订单吗？',
      confirmButtonText: '确定取消',
      cancelButtonText: '再想想'
    })
  } catch (e) {
    return
  }
  try {
    await cancelOrder(orderNo, { reason: '用户取消' })
    showToast('订单已取消')
    load()
  } catch (e) {
    // 错误提示已由请求层处理
  }
}

async function doConfirmReceive() {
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
    await confirmOrder(orderNo)
    showToast('已确认收货')
    load()
  } catch (e) {
    // 错误提示已由请求层处理
  }
}

async function viewLogistics() {
  const company = order.value?.trackingCompany || '暂无物流公司'
  const no = order.value?.trackingNo || '暂无物流单号'
  try {
    await showDialog({
      title: '物流信息',
      message: `物流公司：${company}\n物流单号：${no}`,
      confirmButtonText: '复制单号',
      showCancelButton: false
    })
    if (order.value?.trackingNo) {
      await copyText(order.value.trackingNo)
      showToast('已复制')
    }
  } catch (e) {
    // 关闭弹窗
  }
}

function chooseProof() {
  fileInput.value?.click()
}

async function onFileChange(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file) return
  uploading.value = true
  try {
    const data = await uploadImage(file)
    const proofUrl = data?.url || data?.path || (typeof data === 'string' ? data : '')
    if (!proofUrl) {
      showToast('上传失败，请重试')
      return
    }
    await uploadProof(orderNo, { proofUrl })
    showToast('凭证已提交')
    load()
  } catch (e) {
    // 错误提示已由请求层处理
  } finally {
    uploading.value = false
  }
}

function buyAgain() {
  const item = items.value[0]
  if (item?.productId) router.push(`/product/${item.productId}`)
  else router.push('/')
}

onMounted(load)
</script>

<template>
  <div class="page order-detail">
    <van-nav-bar title="订单详情" left-arrow fixed placeholder @click-left="router.back()" />

    <div v-if="loading" class="loading muted">加载中...</div>

    <template v-else-if="order">
      <div class="status-card">
        <div class="status-name">{{ statusText(status) }}</div>
        <div class="status-hint">{{ statusHint }}</div>
        <div class="service-entry pressable" @click="router.push({ path: '/chat', query: { orderNo } })">
          <van-icon name="service-o" /> 联系客服
        </div>
      </div>

      <div v-if="status !== 5" class="card">
        <van-steps :active="activeStep" active-color="#1f5f4f" direction="vertical">
          <van-step v-for="(step, index) in steps" :key="index">
            <div class="step-title">{{ step.text }}</div>
            <div v-if="step.desc" class="muted step-desc">{{ step.desc }}</div>
          </van-step>
        </van-steps>
      </div>

      <div class="card">
        <div class="section-title">收货信息</div>
        <template v-if="receiver">
          <div class="receiver-line">
            <span class="receiver-name">{{ receiver.name }}</span>
            <span class="muted">{{ receiver.phone }}</span>
          </div>
          <div class="receiver-address">
            {{ receiver.province }}{{ receiver.city }}{{ receiver.district }} {{ receiver.detail }}
          </div>
        </template>
        <div v-else class="muted">暂无收货信息</div>
        <div v-if="[0, 1, 2].includes(status)" class="addr-edit text-btn" @click="showAddress = true">
          修改收货地址
        </div>
      </div>

      <div class="card">
        <div class="section-title">商品明细</div>
        <div v-for="(item, index) in items" :key="index" class="item">
          <div class="thumb">
            <img v-if="item.productImage" :src="item.productImage" :alt="item.productName" />
            <div v-else class="img-ph thumb-ph">{{ (item.productName || '商').slice(0, 1) }}</div>
          </div>
          <div class="item-info">
            <div class="item-name">{{ item.productName }}</div>
            <div class="muted item-spec">{{ item.specText || '默认规格' }}</div>
          </div>
          <div class="item-price">
            <div>¥{{ formatPrice(item.price) }}</div>
            <div class="muted">× {{ item.quantity }}</div>
          </div>
        </div>
      </div>

      <div class="card">
        <div class="row"><span>商品小计</span><span>¥{{ formatPrice(order.goodsAmount) }}</span></div>
        <div class="row">
          <span>运费</span>
          <span>{{ Number(order.freightAmount) > 0 ? `¥${formatPrice(order.freightAmount)}` : '包邮' }}</span>
        </div>
        <div class="divider"></div>
        <div class="row total"><span>应付合计</span><span class="price">¥{{ formatPrice(order.payAmount) }}</span></div>
      </div>

      <div class="card">
        <div class="section-title">订单信息</div>
        <div class="row">
          <span>订单号</span>
          <span>
            {{ order.orderNo }}
            <van-icon name="notes-o" class="copy-icon" @click="copy(order.orderNo)" />
          </span>
        </div>
        <div class="row"><span>下单时间</span><span>{{ formatTime(order.createdAt) }}</span></div>
        <div v-if="order.payExpireAt && status === 0" class="row">
          <span>支付截止</span><span>{{ formatTime(order.payExpireAt) }}</span>
        </div>
        <div v-if="order.trackingNo" class="row">
          <span>物流</span>
          <span>
            {{ order.trackingCompany }} {{ order.trackingNo }}
            <van-icon name="notes-o" class="copy-icon" @click="copy(order.trackingNo)" />
          </span>
        </div>
        <div class="row"><span>备注</span><span>{{ order.remark || '无' }}</span></div>
        <div v-if="order.proofRejectReason" class="row reject">
          <span>驳回原因</span><span>{{ order.proofRejectReason }}</span>
        </div>
      </div>

      <div v-if="order.proofUrl" class="card">
        <div class="section-title">付款凭证</div>
        <img :src="order.proofUrl" alt="付款凭证" class="proof-img" />
        <div v-if="order.proofUploadedAt" class="muted proof-time">
          上传于 {{ formatTime(order.proofUploadedAt) }}
        </div>
      </div>

      <div class="bottom-bar">
        <template v-if="status === 0">
          <van-button round plain size="small" @click="doCancel">取消订单</van-button>
          <div class="bar-amount">
            应付
            <b>¥{{ formatPrice(order.payAmount) }}</b>
          </div>
          <van-button round type="primary" @click="router.push(`/pay/${orderNo}`)">去支付</van-button>
        </template>

        <template v-else-if="status === 1">
          <van-button round plain size="small" @click="doCancel">取消订单</van-button>
          <van-button round plain size="small" @click="showAddress = true">修改地址</van-button>
          <van-button round type="primary" :loading="uploading" @click="chooseProof">上传凭证</van-button>
        </template>

        <template v-else-if="status === 2">
          <van-button v-if="!order.cancelRequestedAt" round plain @click="doCancel">申请取消</van-button>
          <van-tag v-else plain type="warning">已申请取消，等待店主处理</van-tag>
          <van-button round type="primary" @click="showAddress = true">修改地址</van-button>
        </template>

        <template v-else-if="status === 3">
          <van-button round plain @click="viewLogistics">查看物流</van-button>
          <van-button round type="primary" @click="doConfirmReceive">确认收货</van-button>
        </template>

        <template v-else>
          <van-button round type="primary" @click="buyAgain">再次购买</van-button>
        </template>
      </div>

      <OrderAddressPopup v-model:show="showAddress" :order-no="orderNo" @updated="load" />
      <input ref="fileInput" type="file" accept="image/*" hidden @change="onFileChange" />
    </template>
  </div>
</template>

<style scoped>
.order-detail {
  padding-bottom: calc(84px + env(safe-area-inset-bottom));
}

.loading {
  padding: 80px 0;
  text-align: center;
}

.status-card {
  padding: calc(18px + env(safe-area-inset-top)) 18px 18px;
  background: var(--brand);
  color: #fff;
}

.status-name {
  font-size: 21px;
  font-weight: 600;
}

.status-hint {
  margin-top: 6px;
  font-size: 12px;
  opacity: 0.86;
  line-height: 1.5;
}

.service-entry {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  margin-top: 12px;
  font-size: 12px;
  opacity: 0.92;
  cursor: pointer;
}

.card {
  margin-top: 12px;
}

.step-title {
  font-size: 13px;
}

.step-desc {
  margin-top: 2px;
  font-size: 11px;
}

.receiver-line {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 15px;
}

.receiver-name {
  font-weight: 600;
}

.receiver-address {
  margin-top: 6px;
  font-size: 13px;
  line-height: 1.6;
  color: #4a5450;
}

.addr-edit {
  margin-top: 10px;
  font-size: 13px;
}

.item {
  display: flex;
  gap: 10px;
  padding: 8px 0;
  border-top: 1px solid var(--line);
}

.item:first-of-type {
  border-top: none;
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

.item-info {
  flex: 1;
  min-width: 0;
}

.item-name {
  font-size: 13px;
  line-height: 1.45;
}

.item-spec {
  margin-top: 4px;
  font-size: 12px;
}

.item-price {
  flex: none;
  text-align: right;
  font-size: 13px;
}

.total .price {
  font-size: 17px;
}

.copy-icon {
  margin-left: 6px;
  color: var(--muted);
  vertical-align: middle;
}

.reject {
  color: var(--danger);
}

.proof-img {
  width: 100%;
  border-radius: 8px;
  display: block;
  background: #f2f4f3;
}

.proof-time {
  margin-top: 6px;
  font-size: 12px;
}

.bottom-bar {
  justify-content: flex-end;
}

.bottom-bar .bar-amount {
  text-align: right;
  margin-right: 4px;
}
</style>
