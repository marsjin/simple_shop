<script setup>
import { ref, computed, onMounted } from 'vue'
import { showDialog } from 'vant'
import { getPublicSettings } from '@/api/setting'
import { getCategories, getProducts } from '@/api/product'
import ProductCard from '@/components/ProductCard.vue'

const PAGE_SIZE = 10

const shopName = ref('极简商城')
const serviceContact = ref('')
const categories = ref([])
const activeRootId = ref('')
const activeSecondId = ref('')
const activeCategoryId = ref('')

const rootCategories = computed(() =>
  categories.value.filter((item) => Number(item.level) === 1)
)
const childCategories = computed(() => {
  if (!activeRootId.value) return []
  return categories.value.filter((item) => Number(item.parentId) === Number(activeRootId.value))
})
const grandChildCategories = computed(() => {
  if (!activeSecondId.value) return []
  return categories.value.filter((item) => Number(item.parentId) === Number(activeSecondId.value))
})
const activeRootName = computed(() => {
  const root = rootCategories.value.find((item) => item.id === activeRootId.value)
  return root ? root.name : ''
})
const activeSecondName = computed(() => {
  const second = childCategories.value.find((item) => item.id === activeSecondId.value)
  return second ? second.name : ''
})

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
    categories.value = Array.isArray(data) ? data : data?.list || []
  } catch (e) {
    categories.value = []
  }
}

async function fetchPage() {
  const data = await getProducts({
    categoryId: activeCategoryId.value || undefined,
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

function reload() {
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

function selectAll() {
  if (activeRootId.value === '' && activeCategoryId.value === '') return
  activeRootId.value = ''
  activeSecondId.value = ''
  activeCategoryId.value = ''
  reload()
}

function selectRoot(id) {
  if (activeRootId.value === id && activeCategoryId.value === id) return
  activeRootId.value = id
  activeSecondId.value = ''
  activeCategoryId.value = id
  reload()
}

function selectChild(id) {
  if (activeCategoryId.value === id) return
  activeSecondId.value = id
  activeCategoryId.value = id
  reload()
}

function selectGrandChild(id) {
  if (activeCategoryId.value === id) return
  activeCategoryId.value = id
  reload()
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
        :class="['cat', { active: activeRootId === '' }]"
        @click="selectAll"
      >
        全部
      </div>
      <div
        v-for="cat in rootCategories"
        :key="cat.id"
        :class="['cat', { active: Number(activeRootId) === Number(cat.id) }]"
        @click="selectRoot(cat.id)"
      >
        {{ cat.name }}
      </div>
    </div>
    <div v-if="childCategories.length" class="cats sub">
      <div
        :class="['cat', { active: Number(activeCategoryId) === Number(activeRootId) }]"
        @click="selectRoot(activeRootId)"
      >
        全部{{ activeRootName }}
      </div>
      <div
        v-for="cat in childCategories"
        :key="cat.id"
        :class="['cat', { active: Number(activeCategoryId) === Number(cat.id) }]"
        @click="selectChild(cat.id)"
      >
        {{ cat.name }}
      </div>
    </div>
    <div v-if="grandChildCategories.length" class="cats sub">
      <div
        :class="['cat', { active: Number(activeCategoryId) === Number(activeSecondId) }]"
        @click="selectChild(activeSecondId)"
      >
        全部{{ activeSecondName }}
      </div>
      <div
        v-for="cat in grandChildCategories"
        :key="cat.id"
        :class="['cat', { active: Number(activeCategoryId) === Number(cat.id) }]"
        @click="selectGrandChild(cat.id)"
      >
        {{ cat.name }}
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

.cats.sub {
  padding-top: 0;
}

.cats.sub .cat {
  padding: 4px 12px;
  font-size: 12px;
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
