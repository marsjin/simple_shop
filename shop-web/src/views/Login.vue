<script setup>
import { ref, computed, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast, showDialog } from 'vant'
import { sendCode, login } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const phone = ref('')
const code = ref('')
const agreed = ref(false)
const sending = ref(false)
const submitting = ref(false)
const countdown = ref(0)
let timer = null

const canSend = computed(() => /^1\d{10}$/.test(phone.value) && countdown.value === 0 && !sending.value)

function startCountdown() {
  countdown.value = 60
  timer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0) clearInterval(timer)
  }, 1000)
}

async function getCode() {
  if (!/^1\d{10}$/.test(phone.value)) {
    showToast('请输入正确的手机号')
    return
  }
  sending.value = true
  try {
    const data = await sendCode(phone.value)
    const devCode = data?.code || data?.devCode || (typeof data === 'string' || typeof data === 'number' ? String(data) : '')
    if (devCode) {
      code.value = String(devCode)
      showToast(`开发环境验证码：${devCode}`)
    } else {
      showToast('验证码已发送')
    }
    startCountdown()
  } catch (e) {
    // 错误提示已由请求层处理
  } finally {
    sending.value = false
  }
}

function showAgreement() {
  showDialog({
    title: '用户协议',
    message:
      '本页面为演示用占位协议。用户在本商城下单即视为同意：下单后请按页面提示完成线下转账并保留凭证，商品由店主确认收款后安排发货。',
    confirmButtonText: '我知道了'
  })
}

async function submit() {
  if (!/^1\d{10}$/.test(phone.value)) {
    showToast('请输入正确的手机号')
    return
  }
  if (!/^\d{4,8}$/.test(code.value)) {
    showToast('请输入验证码')
    return
  }
  if (!agreed.value) {
    showToast('请先阅读并同意用户协议')
    return
  }
  submitting.value = true
  try {
    const data = await login({ phone: phone.value, code: code.value })
    userStore.setLogin(data || {})
    showToast('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    router.replace(redirect)
  } catch (e) {
    // 错误提示已由请求层处理
  } finally {
    submitting.value = false
  }
}

onUnmounted(() => {
  if (timer) clearInterval(timer)
})
</script>

<template>
  <div class="page login">
    <van-nav-bar left-arrow fixed placeholder @click-left="router.back()" />

    <div class="login-head">
      <div class="brand-mark">极简</div>
      <h2>手机号登录</h2>
      <p class="muted">未注册的手机号验证通过后将自动注册</p>
    </div>

    <div class="form">
      <div class="field">
        <span class="label">手机号</span>
        <input v-model.trim="phone" type="tel" maxlength="11" placeholder="请输入手机号" />
      </div>
      <div class="field">
        <span class="label">验证码</span>
        <input v-model.trim="code" type="tel" maxlength="8" placeholder="请输入验证码" />
        <button class="code-btn" :disabled="!canSend" @click="getCode">
          {{ countdown > 0 ? `${countdown}s` : '获取验证码' }}
        </button>
      </div>
    </div>

    <div class="agree">
      <van-checkbox v-model="agreed" icon-size="15px">我已阅读并同意</van-checkbox>
      <span class="text-btn" @click="showAgreement">《用户协议》</span>
    </div>

    <div class="submit">
      <van-button type="primary" block round :loading="submitting" @click="submit">登录</van-button>
    </div>

    <p class="dev-tip muted">开发环境验证码会直接填入输入框</p>
  </div>
</template>

<style scoped>
.login {
  background: #fff;
}

.login-head {
  padding: 44px 24px 26px;
}

.brand-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 46px;
  height: 46px;
  border-radius: 12px;
  background: var(--brand);
  color: #fff;
  font-size: 15px;
  font-weight: 600;
  letter-spacing: 1px;
}

h2 {
  margin: 18px 0 6px;
  font-size: 22px;
  font-weight: 600;
}

p {
  margin: 0;
  font-size: 12px;
}

.form {
  padding: 0 24px;
}

.field {
  display: flex;
  align-items: center;
  border-bottom: 1px solid var(--line);
  padding: 14px 0;
}

.label {
  width: 66px;
  flex: none;
  font-size: 14px;
  color: #4a5450;
}

input {
  flex: 1;
  min-width: 0;
  border: none;
  outline: none;
  font-size: 15px;
  background: transparent;
  color: var(--text);
}

input::placeholder {
  color: #b6bfbb;
}

.code-btn {
  flex: none;
  border: none;
  background: transparent;
  color: var(--brand);
  font-size: 13px;
  padding: 4px 0 4px 10px;
}

.code-btn:disabled {
  color: #b6bfbb;
}

.agree {
  display: flex;
  align-items: center;
  padding: 18px 24px 0;
  font-size: 12px;
  color: var(--muted);
}

.submit {
  padding: 24px;
}

.dev-tip {
  text-align: center;
  font-size: 12px;
}
</style>
