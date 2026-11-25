<template>
  <div class="page">
    <div class="page-head">
      <h2>访问日志</h2>
    </div>

    <el-card shadow="never" class="filter-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="来源">
          <el-select v-model="query.source" placeholder="全部" clearable style="width: 140px">
            <el-option label="前台" value="FRONTEND" />
            <el-option label="后台" value="ADMIN" />
          </el-select>
        </el-form-item>
        <el-form-item label="访问时间">
          <el-date-picker
            v-model="query.dateRange"
            type="daterange"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            value-format="YYYY-MM-DD"
            style="width: 260px"
          />
        </el-form-item>
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="页面路径 / 标题 / IP"
            clearable
            style="width: 220px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading" row-key="id">
        <el-table-column label="访问时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="来源" width="90">
          <template #default="{ row }">
            <el-tag :type="row.source === 'ADMIN' ? 'warning' : 'success'" size="small">
              {{ row.source === 'ADMIN' ? '后台' : '前台' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="页面路径" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ row.pagePath || '-' }}</template>
        </el-table-column>
        <el-table-column label="页面标题" width="130" show-overflow-tooltip>
          <template #default="{ row }">{{ row.pageTitle || '-' }}</template>
        </el-table-column>
        <el-table-column label="访问者" width="110">
          <template #default="{ row }">
            <span v-if="row.adminId">管理员 #{{ row.adminId }}</span>
            <span v-else-if="row.userId">用户 #{{ row.userId }}</span>
            <span v-else>游客</span>
          </template>
        </el-table-column>
        <el-table-column label="IP" width="130">
          <template #default="{ row }">{{ row.ip || '-' }}</template>
        </el-table-column>
        <el-table-column label="设备" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ deviceText(row.userAgent) }}</template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="[20, 50, 100]"
          background
          layout="total, sizes, prev, pager, next"
          @current-change="fetchList"
          @size-change="handleSearch"
        />
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { listAccessLogs } from '@/api/log'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const list = ref([])
const total = ref(0)

const query = reactive({
  page: 1,
  size: 20,
  source: '',
  keyword: '',
  dateRange: []
})

function deviceText(ua) {
  if (!ua) {
    return '-'
  }
  if (/iPhone|Android|Mobile/i.test(ua)) {
    return '手机浏览器'
  }
  if (/Macintosh|Mac OS X/i.test(ua)) {
    return 'Mac 桌面浏览器'
  }
  if (/Windows/i.test(ua)) {
    return 'Windows 桌面浏览器'
  }
  return ua
}

async function fetchList() {
  loading.value = true
  try {
    const data = await listAccessLogs({
      page: query.page,
      size: query.size,
      source: query.source || undefined,
      keyword: query.keyword || undefined,
      startDate: query.dateRange?.[0] || undefined,
      endDate: query.dateRange?.[1] || undefined
    })
    list.value = data.list || []
    total.value = data.total || 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.page = 1
  fetchList()
}

function handleReset() {
  query.source = ''
  query.keyword = ''
  query.dateRange = []
  query.page = 1
  fetchList()
}

onMounted(fetchList)
</script>

<style scoped>
.pager {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
</style>
