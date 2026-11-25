<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getAddresses } from '@/api/address'

// 地址选择弹层：供确认订单、订单修改地址复用
const props = defineProps({
  show: { type: Boolean, default: false },
  selectedId: { type: [Number, String], default: '' },
  confirmText: { type: String, default: '确定' }
})
const emit = defineEmits(['update:show', 'select'])
const router = useRouter()

const list = ref([])
const loading = ref(false)
const current = ref(props.selectedId)

async function load() {
  loading.value = true
  try {
    const data = await getAddresses()
    list.value = Array.isArray(data) ? data : data?.list || []
  } finally {
    loading.value = false
  }
}

function onOpen() {
  current.value = props.selectedId
  load()
}

function choose(item) {
  current.value = item.id
}

function confirm() {
  const item = list.value.find((a) => a.id === current.value)
  if (!item) {
    showToast('请选择收货地址')
    return
  }
  emit('select', item)
  emit('update:show', false)
}

function goAdd() {
  emit('update:show', false)
  router.push({ path: '/address/edit', query: { redirect: router.currentRoute.value.fullPath } })
}

defineExpose({ load })
</script>

<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    :style="{ maxWidth: '480px', left: '50%', transform: 'translateX(-50%)' }"
    @update:show="emit('update:show', $event)"
    @open="onOpen"
  >
    <div class="picker">
      <div class="picker-head">
        <span>选择收货地址</span>
        <van-icon name="cross" class="close" @click="emit('update:show', false)" />
      </div>
      <div v-if="loading" class="picker-loading">加载中...</div>
      <div v-else-if="!list.length" class="picker-empty">
        <div class="muted">还没有收货地址</div>
        <van-button size="small" type="primary" round @click="goAdd">新增地址</van-button>
      </div>
      <div v-else class="picker-list">
        <div
          v-for="item in list"
          :key="item.id"
          :class="['addr-item', { active: item.id === current }]"
          @click="choose(item)"
        >
          <div class="addr-top">
            <span class="receiver">{{ item.receiverName }}</span>
            <span class="muted">{{ item.receiverPhone }}</span>
            <van-tag v-if="item.isDefault" type="primary" plain>默认</van-tag>
          </div>
          <div class="addr-detail">{{ item.province }}{{ item.city }}{{ item.district }} {{ item.detail }}</div>
        </div>
      </div>
      <div class="picker-foot">
        <van-button block round plain type="primary" @click="goAdd">新增地址</van-button>
        <van-button block round type="primary" @click="confirm">{{ confirmText }}</van-button>
      </div>
    </div>
  </van-popup>
</template>

<style scoped>
.picker {
  padding: 16px 16px calc(16px + env(safe-area-inset-bottom));
  max-height: 78vh;
  display: flex;
  flex-direction: column;
}

.picker-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 15px;
  font-weight: 600;
  margin-bottom: 12px;
}

.close {
  color: var(--muted);
  font-size: 16px;
}

.picker-loading,
.picker-empty {
  padding: 32px 0;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
}

.picker-list {
  overflow-y: auto;
  flex: 1;
  margin-bottom: 12px;
}

.addr-item {
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 10px 12px;
  margin-bottom: 8px;
}

.addr-item.active {
  border-color: var(--brand);
  background: var(--brand-soft);
}

.addr-top {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.receiver {
  font-weight: 600;
}

.addr-detail {
  margin-top: 4px;
  font-size: 12px;
  color: var(--muted);
  line-height: 1.5;
}

.picker-foot {
  display: flex;
  gap: 10px;
}
</style>
