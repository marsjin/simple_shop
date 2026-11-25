<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import TabBar from '@/components/TabBar.vue'

const route = useRoute()
const showTab = computed(() => Boolean(route.meta.showTab))
</script>

<template>
  <div class="app-shell">
    <router-view />
    <TabBar v-if="showTab" />
  </div>
</template>
