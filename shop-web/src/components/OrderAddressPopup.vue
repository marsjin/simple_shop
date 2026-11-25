<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getAddresses } from '@/api/address'
import { updateOrderAddress } from '@/api/order'

// 修改订单地址弹层：可选择地址并决定是否同步地址簿
const props = defineProps({
  show: { type: Boolean, default: false },
  orderNo: { type: String, default: '' }
})
const emit = defineEmits(['update:show', 'updated'])
const router = useRouter()

const list = ref([])
const current = ref('')
const updateBook = ref(true)
const loading = ref(false)
const saving = ref(false)

async function load() {
  loading.value = true
  current.value = ''
  try {
    const data = await getAddresses()
    list.value = Array.isArray(data) ? data : data?.list || []
    const def = list.value.find((a) => Number(a.isDefault) === 1) || list.value[0]
    current.value = def?.id || ''
  } catch (e) {
    list.value = []
  } finally {
    loading.value = false
  }
}

function goAdd() {
  emit('update:show', false)
  router.push({ path: '/address/edit', query: { redirect: router.currentRoute.value.fullPath } })
}

async function confirm() {
  if (!current.value) {
    showToast('请选择收货地址')
    return
  }
  saving.value = true
  try {
    await updateOrderAddress(props.orderNo, {
      addressId: current.value,
      updateBook: updateBook.value
    })
    showToast('地址已修改')
    emit('update:show', false)
    emit('updated')
  } catch (e) {
    // 错误提示已由请求层处理
  } finally {
    saving.value = false
  }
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
    @open="load"
  >
    <div class="popup">
      <div class="popup-head">
        <span>修改收货地址</span>
        <van-icon name="cross" class="close" @click="emit('update:show', false)" />
      </div>

      <div v-if="loading" class="popup-tip muted">加载中...</div>
      <div v-else-if="!list.length" class="popup-tip">
        <span class="muted">还没有收货地址</span>
        <van-button size="small" round type="primary" @click="goAdd">新增地址</van-button>
      </div>
      <div v-else class="popup-list">
        <div
          v-for="item in list"
          :key="item.id"
          :class="['addr', { active: item.id === current }]"
          @click="current = item.id"
        >
          <div class="addr-top">
            <span class="receiver">{{ item.receiverName }}</span>
            <span class="muted">{{ item.receiverPhone }}</span>
            <van-tag v-if="Number(item.isDefault) === 1" type="primary" plain>默认</van-tag>
          </div>
          <div class="addr-detail">{{ item.province }}{{ item.city }}{{ item.district }} {{ item.detail }}</div>
        </div>
      </div>

      <div class="switch-row">
        <span>同时更新我的地址簿</span>
        <van-switch v-model="updateBook" size="20px" active-color="#1f5f4f" />
      </div>

      <div class="popup-foot">
        <van-button block round plain type="primary" @click="goAdd">新增地址</van-button>
        <van-button block round type="primary" :loading="saving" @click="confirm">确定</van-button>
      </div>
    </div>
  </van-popup>
</template>

<style scoped>
.popup {
  padding: 16px 16px calc(16px + env(safe-area-inset-bottom));
  display: flex;
  flex-direction: column;
  max-height: 80vh;
}

.popup-head {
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

.popup-tip {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 30px 0;
  text-align: center;
}

.popup-list {
  overflow-y: auto;
  margin-bottom: 12px;
}

.addr {
  border: 1px solid var(--line);
  border-radius: 10px;
  padding: 10px 12px;
  margin-bottom: 8px;
}

.addr.active {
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

.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-top: 1px solid var(--line);
  font-size: 13px;
}

.popup-foot {
  display: flex;
  gap: 10px;
  margin-top: 10px;
}
</style>
