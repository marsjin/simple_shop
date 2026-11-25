<script setup>
// 底部 TabBar：仅在首页、订单列表、我的三个页面出现
</script>

<template>
  <van-tabbar route :border="false" active-color="#1f5f4f" inactive-color="#8a9490">
    <van-tabbar-item replace to="/" icon="home-o">首页</van-tabbar-item>
    <van-tabbar-item replace to="/orders" icon="orders-o">订单</van-tabbar-item>
    <van-tabbar-item replace to="/me" icon="user-o">我的</van-tabbar-item>
  </van-tabbar>
</template>
