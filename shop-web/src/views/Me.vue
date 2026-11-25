<script setup>
import { ref, computed } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showDialog } from 'vant'
import { useUserStore } from '@/stores/user'
import { getPublicSettings } from '@/api/setting'
import { maskPhone } from '@/utils/format'

const router = useRouter()
const userStore = useUserStore()
const serviceContact = ref('')

const phone = computed(() => userStore.user?.phone || '')
const nickname = computed(() => userStore.user?.nickname || '')

async function loadService() {
  try {
    const data = await getPublicSettings()
    serviceContact.value = data?.serviceContact || ''
  } catch (e) {
    serviceContact.value = ''
  }
}

function contactService() {
  showDialog({
    title: '联系客服',
    message: serviceContact.value || '暂未配置客服联系方式，请到店咨询',
    confirmButtonText: '知道了'
  })
}

async function logout() {
  try {
    await showConfirmDialog({
      title: '退出登录',
      message: '退出后需重新登录才能查看订单，确定退出吗？',
      confirmButtonText: '退出',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  userStore.logout()
  router.replace('/')
}

loadService()
</script>

<template>
  <div class="page page--tabbar me">
    <div class="profile">
      <div class="avatar">{{ nickname ? nickname.slice(0, 1) : (phone || '客').slice(-1) }}</div>
      <div class="profile-info">
        <div class="phone">{{ maskPhone(phone) || '未绑定手机号' }}</div>
        <div class="nick muted">{{ nickname || '欢迎回来' }}</div>
      </div>
    </div>

    <van-cell-group inset class="menu">
      <van-cell title="我的订单" is-link icon="orders-o" @click="router.push('/orders')" />
      <van-cell title="购物车" is-link icon="shopping-cart-o" @click="router.push('/cart')" />
      <van-cell title="收货地址" is-link icon="location-o" @click="router.push('/addresses')" />
      <van-cell title="联系客服" is-link icon="service-o" @click="contactService" />
    </van-cell-group>

    <van-cell-group inset class="menu">
      <van-cell title="退出登录" class="logout-cell" @click="logout" />
    </van-cell-group>

    <div class="version muted">极简商城 v1.0</div>
  </div>
</template>

<style scoped>
.me {
  background: var(--page-bg);
}

.profile {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: calc(28px + env(safe-area-inset-top)) 20px 26px;
  background: var(--brand);
  color: #fff;
}

.avatar {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.18);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  font-weight: 600;
}

.phone {
  font-size: 18px;
  font-weight: 600;
}

.nick {
  margin-top: 4px;
  font-size: 12px;
  opacity: 0.8;
}

.menu {
  margin-top: 12px;
  border-radius: 12px;
  overflow: hidden;
}

.logout-cell {
  justify-content: center;
  color: var(--danger);
}

.logout-cell :deep(.van-cell__title) {
  text-align: center;
}

.version {
  margin-top: 28px;
  text-align: center;
  font-size: 12px;
}
</style>
