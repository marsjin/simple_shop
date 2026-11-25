<script setup>
import { ref, onMounted } from 'vue'
import { showDialog } from 'vant'
import { getPublicSettings } from '@/api/setting'
import { getCategories, getProducts } from '@/api/product'
import ProductCard from '@/components/ProductCard.vue'

const PAGE_SIZE = 10

const shopName = ref('极简商城')
const serviceContact = ref('')
const categories = ref([])
const tabs = ref([{ id: '', name: '全部' }])
const activeCategory = ref('')

const list = ref([])
const page = ref(1)
const loading = ref(false)
const finished = ref(false)
const refreshing = ref(false)

async function loadSettings() {
  try {
    const data = await getPublicSettings()
    if (data) {
      shopName.value = data.shopName || shopName.value
      serviceContact.value = data.serviceContact || ''
    }
  } catch (e) {
    // 设置加载失败不影响浏览
  }
}

async function loadCategories() {
  try {
    const data = await getCategories()
    const rows = Array.isArray(data) ? data : data?.list || []
    categories.value = rows
    // 后端若自带「全部」分类则不再重复展示
    tabs.value = [{ id: '', name: '全部' }, ...rows.filter((c) => c.name !== '全部')]
  } catch (e) {
    tabs.value = [{ id: '', name: '全部' }]
  }
}

async function fetchPage() {
  const data = await getProducts({
    categoryId: activeCategory.value || undefined,
    page: page.value,
    size: PAGE_SIZE
  })
  const rows = Array.isArray(data) ? data : data?.list || data?.records || data?.rows || []
  const total = typeof data?.total === 'number' ? data.total : null
  list.value.push(...rows)
  page.value += 1
  if (!rows.length || rows.length < PAGE_SIZE || (total !== null && list.value.length >= total)) {
    finished.value = true
  }
}

function onLoad() {
  if (refreshing.value) return
  fetchPage()
    .catch(() => {
      finished.value = true
    })
    .finally(() => {
      loading.value = false
    })
}

async function onRefresh() {
  list.value = []
  page.value = 1
  finished.value = false
  loading.value = true
  try {
    await fetchPage()
  } catch (e) {
    finished.value = true
  } finally {
    loading.value = false
    refreshing.value = false
  }
}

function switchCategory(id) {
  if (activeCategory.value === id) return
  activeCategory.value = id
  list.value = []
  page.value = 1
  finished.value = false
  loading.value = true
  fetchPage()
    .catch(() => {
      finished.value = true
    })
    .finally(() => {
      loading.value = false
    })
}

function showService() {
  showDialog({
    title: '联系客服',
    message: serviceContact.value || '暂未配置客服联系方式，请到店咨询',
    confirmButtonText: '知道了'
  })
}

onMounted(() => {
  loadSettings()
  loadCategories()
})
</script>

<template>
  <div class="page page--tabbar home">
    <div class="home-head">
      <div class="shop-name">{{ shopName }}</div>
      <div class="service pressable" @click="showService">
        <van-icon name="service-o" />
        <span>客服</span>
      </div>
    </div>

    <div class="cats">
      <div
        v-for="tab in tabs"
        :key="tab.id"
        :class="['cat', { active: activeCategory === tab.id }]"
        @click="switchCategory(tab.id)"
      >
        {{ tab.name }}
      </div>
    </div>

    <van-pull-refresh v-model="refreshing" @refresh="onRefresh">
      <van-list
        v-model:loading="loading"
        :finished="finished"
        :finished-text="list.length ? '没有更多了' : ''"
        @load="onLoad"
      >
        <div v-if="list.length" class="grid">
          <ProductCard v-for="item in list" :key="item.id" :product="item" />
        </div>
        <div v-else-if="finished && !loading" class="empty-wrap">
          <van-icon name="bag-o" size="42" />
          <span>暂无商品</span>
        </div>
      </van-list>
    </van-pull-refresh>
  </div>
</template>

<style scoped>
.home {
  background: #fff;
}

.home-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: calc(12px + env(safe-area-inset-top)) 16px 10px;
}

.shop-name {
  font-size: 19px;
  font-weight: 600;
  letter-spacing: 0.5px;
}

.service {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  color: var(--muted);
}

.cats {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding: 4px 16px 12px;
  scrollbar-width: none;
}

.cats::-webkit-scrollbar {
  display: none;
}

.cat {
  flex: none;
  padding: 6px 14px;
  border-radius: 16px;
  background: #f2f4f3;
  color: #59635f;
  font-size: 13px;
  white-space: nowrap;
}

.cat.active {
  background: var(--brand);
  color: #fff;
}

.grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
  padding: 0 12px 16px;
}

.empty-wrap {
  padding: 90px 0 60px;
}
</style>
