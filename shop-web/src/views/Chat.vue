<script setup>
import { ref, computed, nextTick, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { sendChatMessage, getHotQuestions } from '@/api/chat'
import { getPublicSettings } from '@/api/setting'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const orderNo = computed(() => String(route.query.orderNo || ''))
const productId = computed(() => String(route.query.productId || ''))
const displayName = computed(() => userStore.user?.nickname || '')

// 返回：优先回到进入客服页的来源页；来源缺失或来自登录页则回商城首页
function goBack() {
  const from = sessionStorage.getItem('chatFrom') || ''
  sessionStorage.removeItem('chatFrom')
  if (from && from !== '/login' && !from.startsWith('/login?')) {
    router.replace(from)
  } else {
    router.replace('/')
  }
}

const messages = ref([])
const input = ref('')
const sending = ref(false)
const hot = ref([])
const serviceContact = ref('')
const listRef = ref(null)

function scrollToBottom() {
  nextTick(() => {
    listRef.value?.scrollIntoView({ behavior: 'smooth', block: 'end' })
  })
}

function appendAssistant(data) {
  messages.value.push({
    role: 'assistant',
    reply: data.reply || '',
    quickReplies: data.quickReplies || [],
    quickReplyContexts: data.quickReplyContexts || [],
    handoff: Boolean(data.handoff),
    needLogin: Boolean(data.needLogin)
  })
  scrollToBottom()
}

async function ask(text, extraContext) {
  const question = String(text || input.value || '').trim()
  if (!question || sending.value) return
  input.value = ''
  messages.value.push({ role: 'user', reply: question })
  sending.value = true
  try {
    const context = {}
    if (orderNo.value) context.orderNo = orderNo.value
    if (productId.value) context.productId = productId.value
    Object.assign(context, extraContext || {})
    const data = await sendChatMessage(question, context)
    appendAssistant(data)
  } catch (e) {
    appendAssistant({
      reply: '服务暂时不可用，请稍后再试，或联系客服人工处理。',
      handoff: true
    })
  } finally {
    sending.value = false
    scrollToBottom()
  }
}

function goLogin() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
}

onMounted(async () => {
  const scope = orderNo.value
    ? `（当前订单 ${orderNo.value}）`
    : (productId.value ? '（当前商品）' : '')
  appendAssistant({
    reply: `您好，我是本店智能客服。可以问我商品、运费、支付和订单进度${scope}。`
  })
  try {
    hot.value = await getHotQuestions()
  } catch (e) {
    hot.value = []
  }
  try {
    const settings = await getPublicSettings()
    serviceContact.value = settings?.serviceContact || ''
  } catch (e) {
    serviceContact.value = ''
  }
  scrollToBottom()
})
</script>

<template>
  <div class="page chat-page">
    <van-nav-bar title="智能客服" left-arrow fixed placeholder @click-left="goBack">
      <template #right>
        <span v-if="displayName" class="nav-user">{{ displayName }}</span>
      </template>
    </van-nav-bar>

    <div ref="listRef" class="msg-list">
      <div v-for="(message, index) in messages" :key="index" class="msg-row" :class="message.role">
        <div class="avatar">{{ message.role === 'user' ? '我' : '客' }}</div>
        <div class="bubble-wrap">
          <div class="bubble">{{ message.reply }}</div>

          <div v-if="message.needLogin" class="inline-card need-login">
            <span>登录后即可查询您的订单</span>
            <van-button size="mini" type="primary" @click="goLogin">去登录</van-button>
          </div>

          <div
            v-if="message.handoff && serviceContact && !message.reply.includes(serviceContact)"
            class="inline-card handoff"
          >
            <van-icon name="phone-o" />
            <span>人工客服：{{ serviceContact }}</span>
          </div>

          <div
            v-if="index === messages.length - 1 && message.role === 'assistant' && message.quickReplies && message.quickReplies.length"
            class="quick"
          >
            <van-tag
              v-for="(question, qi) in message.quickReplies.slice(0, 4)"
              :key="question"
              plain
              type="primary"
              @click="ask(question, message.quickReplyContexts && message.quickReplyContexts[qi])"
            >
              {{ question }}
            </van-tag>
          </div>
        </div>
      </div>
    </div>

    <div v-if="hot.length && messages.length === 1" class="hot-card">
      <div class="section-title">大家都在问</div>
      <div class="quick">
        <van-tag v-for="question in hot.slice(0, 6)" :key="question" plain @click="ask(question)">
          {{ question }}
        </van-tag>
      </div>
    </div>

    <form class="composer" @submit.prevent="ask(input)">
      <input
        v-model="input"
        type="text"
        maxlength="200"
        placeholder="请输入您的问题"
        :disabled="sending"
      />
      <van-button round type="primary" size="small" native-type="submit" :loading="sending">
        发送
      </van-button>
    </form>
  </div>
</template>

<style scoped>
.nav-user {
  font-size: 13px;
  color: #66706c;
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chat-page {
  padding-bottom: calc(72px + env(safe-area-inset-bottom));
}

.msg-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 14px 12px 4px;
}

.msg-row {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.msg-row.user {
  flex-direction: row-reverse;
}

.avatar {
  width: 30px;
  height: 30px;
  flex: none;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: var(--brand-soft);
  color: var(--brand);
  font-size: 12px;
}

.msg-row.user .avatar {
  background: #e7e9e8;
  color: #66706c;
}

.bubble-wrap {
  max-width: calc(100% - 46px);
}

.bubble {
  padding: 10px 12px;
  border-radius: 12px;
  background: #fff;
  font-size: 13px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04);
}

.msg-row.user .bubble {
  background: var(--brand);
  color: #fff;
}

.inline-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 8px;
  padding: 8px 10px;
  border-radius: 8px;
  font-size: 12px;
  line-height: 1.5;
}

.need-login {
  background: #fff7e6;
  color: #8a6116;
}

.handoff {
  justify-content: flex-start;
  background: var(--brand-soft);
  color: var(--brand);
  word-break: break-all;
}

.quick {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.hot-card {
  margin: 4px 12px 12px;
  padding: 12px;
  border-radius: 12px;
  background: #fff;
}

.composer {
  position: fixed;
  bottom: 0;
  left: 50%;
  transform: translateX(-50%);
  z-index: 20;
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  max-width: 480px;
  padding: 10px 12px calc(10px + env(safe-area-inset-bottom));
  background: #fff;
  border-top: 1px solid var(--line);
}

.composer input {
  flex: 1;
  min-width: 0;
  padding: 9px 12px;
  border: 1px solid var(--line);
  border-radius: 20px;
  background: var(--page-bg);
  font-size: 14px;
  outline: none;
}

.composer input:focus {
  border-color: var(--brand);
}
</style>
