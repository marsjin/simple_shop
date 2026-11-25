<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getOrder, uploadProof, notifyPaid } from '@/api/order'
import { getPublicSettings } from '@/api/setting'
import { uploadImage } from '@/api/upload'
import { formatPrice, parseDate, statusText } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const orderNo = String(route.params.orderNo)

const order = ref(null)
const settings = ref(null)
const loading = ref(true)
const uploading = ref(false)
const notifying = ref(false)
const remain = ref(0)
const fileInput = ref(null)
let timer = null
let expired = false

const status = computed(() => Number(order.value?.status ?? 0))
const unpaid = computed(() => status.value === 0)

const qrList = computed(() => {
  const list = []
  if (settings.value?.wechatQr) list.push({ label: '微信收款码', url: settings.value.wechatQr })
  if (settings.value?.alipayQr) list.push({ label: '支付宝收款码', url: settings.value.alipayQr })
  return list
})

const countdownText = computed(() => {
  const s = Math.max(0, remain.value)
  const m = String(Math.floor(s / 60)).padStart(2, '0')
  const sec = String(s % 60).padStart(2, '0')
  return `${m}:${sec}`
})

async function load() {
  try {
    order.value = await getOrder(orderNo)
  } catch (e) {
    showToast('订单不存在或已失效')
    router.replace('/orders')
    return
  }
  startCountdown()
  loading.value = false
}

async function loadSettings() {
  try {
    settings.value = await getPublicSettings()
  } catch (e) {
    settings.value = null
  }
}

function startCountdown() {
  if (timer) clearInterval(timer)
  const expire = parseDate(order.value?.payExpireAt)
  const tick = () => {
    if (!expire) {
      remain.value = 0
      return
    }
    remain.value = Math.max(0, Math.floor((expire.getTime() - Date.now()) / 1000))
    if (remain.value <= 0 && !expired && unpaid.value) {
      expired = true
      clearInterval(timer)
      showToast('订单已超时')
      router.replace(`/order/${orderNo}`)
    }
  }
  tick()
  timer = setInterval(tick, 1000)
}

function chooseProof() {
  if (!unpaid.value && status.value !== 1) {
    showToast('当前状态无需上传凭证')
    return
  }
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
    showToast('凭证已提交，等待店主确认')
    await load()
  } catch (e) {
    // 错误提示已由请求层处理
  } finally {
    uploading.value = false
  }
}

async function notifyOwner() {
  notifying.value = true
  try {
    await notifyPaid(orderNo)
    showToast('已通知店主，请等待确认收款')
    router.replace(`/order/${orderNo}`)
  } catch (e) {
    // 错误提示已由请求层处理
  } finally {
    notifying.value = false
  }
}

onMounted(() => {
  load()
  loadSettings()
})

onUnmounted(() => {
  if (timer) clearInterval(timer)
})
</script>

<template>
  <div class="page pay">
    <van-nav-bar title="订单支付" left-arrow fixed placeholder @click-left="router.replace('/orders')" />

    <div v-if="loading" class="loading muted">加载中...</div>

    <template v-else-if="order">
      <div class="card amount-card">
        <div class="muted">应付金额</div>
        <div class="amount">¥{{ formatPrice(order.payAmount) }}</div>
        <div class="muted order-no">订单号 {{ order.orderNo || orderNo }}</div>

        <div v-if="unpaid" class="countdown">
          <van-icon name="clock-o" />
          <span>剩余支付时间 {{ countdownText }}</span>
        </div>
        <div v-else class="status-line">
          <van-tag type="primary" plain>{{ statusText(status) }}</van-tag>
          <span class="muted">该订单已无需继续支付</span>
        </div>
      </div>

      <template v-if="unpaid">
        <div class="card">
          <div class="section-title">收款方式</div>
          <div v-if="qrList.length" class="qr-list">
            <div v-for="qr in qrList" :key="qr.label" class="qr-item">
              <img :src="qr.url" :alt="qr.label" class="qr-img" />
              <div class="muted qr-label">{{ qr.label }}</div>
            </div>
          </div>
          <div v-else class="qr-empty muted">请联系客服获取收款方式</div>
          <div v-if="settings?.payAccountText" class="muted account-tip">{{ settings.payAccountText }}</div>
        </div>

        <div class="card guide-card">
          <div class="guide-title">转账时请在备注中填写订单号后 6 位</div>
          <div class="code-6">{{ (order.orderNo || orderNo).slice(-6) }}</div>
          <div class="muted guide-sub">上传凭证可加快发货，也可直接通知店主已付款</div>
        </div>

        <div class="card actions">
          <van-button block round type="primary" :loading="uploading" @click="chooseProof">
            我已付款，上传凭证
          </van-button>
          <van-button block round plain type="primary" :loading="notifying" @click="notifyOwner">
            我已付款，通知店主
          </van-button>
          <van-button block round plain @click="router.replace('/orders')">稍后支付</van-button>
        </div>

        <input ref="fileInput" type="file" accept="image/*" hidden @change="onFileChange" />
      </template>

      <div v-else class="card">
        <van-button block round type="primary" @click="router.replace(`/order/${orderNo}`)">
          查看订单详情
        </van-button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.pay {
  padding-bottom: 30px;
}

.loading {
  padding: 80px 0;
  text-align: center;
}

.amount-card {
  text-align: center;
  padding: 22px 14px;
  font-size: 13px;
}

.amount {
  margin: 6px 0;
  font-size: 32px;
  font-weight: 600;
  color: var(--brand);
}

.order-no {
  font-size: 12px;
}

.countdown {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-top: 12px;
  padding: 5px 12px;
  border-radius: 14px;
  background: #fdf6e9;
  color: #a5731a;
  font-size: 12px;
}

.status-line {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  margin-top: 14px;
  font-size: 12px;
}

.qr-list {
  display: flex;
  justify-content: space-around;
  gap: 12px;
}

.qr-item {
  text-align: center;
}

.qr-img {
  width: 130px;
  height: 130px;
  object-fit: contain;
  border-radius: 8px;
  background: #f7f9f8;
  border: 1px solid var(--line);
}

.qr-label {
  margin-top: 6px;
  font-size: 12px;
}

.qr-empty {
  padding: 26px 0;
  text-align: center;
  font-size: 13px;
}

.account-tip {
  margin-top: 12px;
  font-size: 12px;
  text-align: center;
  line-height: 1.5;
}

.guide-card {
  text-align: center;
  background: var(--brand-soft);
}

.guide-title {
  font-size: 13px;
  color: var(--brand);
  font-weight: 600;
}

.code-6 {
  margin: 8px 0;
  font-size: 26px;
  letter-spacing: 6px;
  font-weight: 600;
  color: var(--brand);
}

.guide-sub {
  font-size: 12px;
}

.actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
</style>
