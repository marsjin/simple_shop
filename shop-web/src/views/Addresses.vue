<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showToast } from 'vant'
import { getAddresses, removeAddress, setDefaultAddress } from '@/api/address'

const router = useRouter()
const list = ref([])
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    const data = await getAddresses()
    list.value = Array.isArray(data) ? data : data?.list || []
  } catch (e) {
    list.value = []
  } finally {
    loading.value = false
  }
}

function add() {
  router.push('/address/edit')
}

function edit(item) {
  router.push(`/address/edit/${item.id}`)
}

async function setDefault(item) {
  if (Number(item.isDefault) === 1) return
  try {
    await setDefaultAddress(item.id)
    showToast('已设为默认')
    load()
  } catch (e) {
    // 错误提示已由请求层处理
  }
}

async function remove(item) {
  try {
    await showConfirmDialog({
      title: '删除地址',
      message: `确定删除「${item.receiverName}」的收货地址吗？`,
      confirmButtonText: '删除',
      cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  try {
    await removeAddress(item.id)
    showToast('已删除')
    load()
  } catch (e) {
    // 错误提示已由请求层处理
  }
}

onMounted(load)
</script>

<template>
  <div class="page addresses">
    <van-nav-bar title="收货地址" left-arrow fixed placeholder @click-left="router.back()">
      <template #right>
        <span class="text-btn" @click="add">新增</span>
      </template>
    </van-nav-bar>

    <div v-if="loading" class="loading muted">加载中...</div>

    <template v-else>
      <div v-if="list.length" class="list">
        <div v-for="item in list" :key="item.id" class="addr-card">
          <div class="addr-top">
            <span class="receiver">{{ item.receiverName }}</span>
            <span class="muted">{{ item.receiverPhone }}</span>
            <van-tag v-if="Number(item.isDefault) === 1" type="primary" plain>默认</van-tag>
          </div>
          <div class="addr-detail">
            {{ item.province }}{{ item.city }}{{ item.district }} {{ item.detail }}
          </div>
          <div class="addr-actions">
            <span class="act" @click="setDefault(item)">
              <van-icon name="success" />
              {{ Number(item.isDefault) === 1 ? '默认地址' : '设为默认' }}
            </span>
            <span class="act" @click="edit(item)">
              <van-icon name="edit" />
              编辑
            </span>
            <span class="act danger" @click="remove(item)">
              <van-icon name="delete-o" />
              删除
            </span>
          </div>
        </div>
      </div>

      <div v-else class="empty-wrap">
        <van-icon name="location-o" size="42" />
        <span>还没有收货地址</span>
        <van-button size="small" round type="primary" @click="add">新增收货地址</van-button>
      </div>
    </template>

    <div v-if="list.length" class="bottom-bar">
      <van-button block round type="primary" @click="add">新增收货地址</van-button>
    </div>
  </div>
</template>

<style scoped>
.addresses {
  padding-bottom: calc(80px + env(safe-area-inset-bottom));
  background: #fff;
}

.loading {
  padding: 60px 0;
  text-align: center;
}

.list {
  padding: 8px 12px;
}

.addr-card {
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 12px;
  margin-bottom: 10px;
}

.addr-top {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
}

.receiver {
  font-weight: 600;
}

.addr-detail {
  margin-top: 6px;
  font-size: 13px;
  line-height: 1.6;
  color: #4a5450;
}

.addr-actions {
  display: flex;
  gap: 18px;
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--line);
  font-size: 12px;
  color: var(--muted);
}

.act {
  display: inline-flex;
  align-items: center;
  gap: 3px;
}

.act.danger {
  margin-left: auto;
  color: var(--danger);
}
</style>
