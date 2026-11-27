<script setup>
// 底部 TabBar：首页、购物车、订单、我的
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/stores/user'
import { getCart } from '@/api/cart'

const route = useRoute()
const userStore = useUserStore()
const cartCount = ref(0)

async function refreshCartCount() {
  if (!userStore.isLoggedIn) {
    cartCount.value = 0
    return
  }
  try {
    const data = await getCart()
    cartCount.value = Number(data?.count) || 0
  } catch (e) {
    cartCount.value = 0
  }
}

watch(() => route.fullPath, refreshCartCount, { immediate: true })
</script>

<template>
  <van-tabbar route :border="false" active-color="#1f5f4f" inactive-color="#8a9490">
    <van-tabbar-item replace to="/" icon="home-o">首页</van-tabbar-item>
    <van-tabbar-item
      replace
      to="/cart"
      icon="shopping-cart-o"
      :badge="cartCount > 0 ? cartCount : ''"
    >
      购物车
    </van-tabbar-item>
    <van-tabbar-item replace to="/orders" icon="orders-o">订单</van-tabbar-item>
    <van-tabbar-item replace to="/chat" icon="service-o">客服</van-tabbar-item>
    <van-tabbar-item replace to="/me" icon="user-o">我的</van-tabbar-item>
  </van-tabbar>
</template>
