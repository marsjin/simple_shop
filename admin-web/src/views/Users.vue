<template>
  <div class="page">
    <div class="page-head">
      <h2>用户管理</h2>
    </div>

    <el-card shadow="never" class="filter-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="手机号">
          <el-input
            v-model="query.phone"
            placeholder="请输入手机号"
            clearable
            style="width: 200px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="注册时间">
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
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading" row-key="id">
        <el-table-column label="手机号" width="160">
          <template #default="{ row }">{{ maskPhone(row.phone) }}</template>
        </el-table-column>
        <el-table-column label="昵称" width="140" show-overflow-tooltip>
          <template #default="{ row }">{{ row.nickname || '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="Number(row.status) === 1 ? 'success' : 'danger'" size="small">
              {{ Number(row.status) === 1 ? '正常' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="注册时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="最近登录" width="160">
          <template #default="{ row }">{{ formatDateTime(row.lastLoginAt) }}</template>
        </el-table-column>
        <el-table-column label="订单数" width="90">
          <template #default="{ row }">{{ userOrderCount(row) }}</template>
        </el-table-column>
        <el-table-column label="累计消费" width="110">
          <template #default="{ row }">{{ formatMoney(userTotalAmount(row)) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="140" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          background
          layout="total, sizes, prev, pager, next"
          @current-change="fetchList"
          @size-change="handleSearch"
        />
      </div>
    </el-card>

    <el-drawer v-model="editVisible" title="编辑用户" size="460px">
      <div v-loading="editLoading">
        <el-form :model="editForm" label-width="80px">
          <el-form-item label="手机号">
            <span>{{ maskPhone(editForm.phone) }}</span>
            <div class="form-tip">手机号为登录账号，不可修改</div>
          </el-form-item>
          <el-form-item label="昵称">
            <el-input v-model="editForm.nickname" placeholder="请输入昵称" maxlength="32" show-word-limit />
          </el-form-item>
          <el-form-item label="状态">
            <el-switch
              v-model="editForm.statusFlag"
              active-text="正常"
              inactive-text="禁用"
              :active-value="1"
              :inactive-value="0"
            />
            <div class="form-tip">禁用后该账号无法在前台登录</div>
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSaveEdit">保存</el-button>
      </template>
    </el-drawer>

    <el-drawer v-model="detailVisible" title="用户详情" size="680px">
      <div v-loading="detailLoading" class="user-detail">
        <template v-if="detail">
          <div class="detail-block">
            <h3 class="detail-title">基本信息</h3>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="手机号">
                <span>{{ showFullPhone ? detail.basic.phone : maskPhone(detail.basic.phone) }}</span>
                <el-button link type="primary" size="small" @click="showFullPhone = !showFullPhone">
                  {{ showFullPhone ? '隐藏' : '查看完整' }}
                </el-button>
              </el-descriptions-item>
              <el-descriptions-item label="昵称">
                {{ detail.basic.nickname || '-' }}
              </el-descriptions-item>
              <el-descriptions-item label="状态">
                {{ Number(detail.basic.status) === 1 ? '正常' : '禁用' }}
              </el-descriptions-item>
              <el-descriptions-item label="注册时间">
                {{ formatDateTime(detail.basic.createdAt) }}
              </el-descriptions-item>
              <el-descriptions-item label="最近登录">
                {{ formatDateTime(detail.basic.lastLoginAt) }}
              </el-descriptions-item>
              <el-descriptions-item label="订单数">
                {{ userOrderCount(detail.basic) }}
              </el-descriptions-item>
              <el-descriptions-item label="累计消费" :span="2">
                {{ formatMoney(userTotalAmount(detail.basic)) }}
              </el-descriptions-item>
            </el-descriptions>
          </div>

          <div class="detail-block">
            <h3 class="detail-title">收货地址（只读）</h3>
            <el-table :data="detail.addresses" size="small" border empty-text="暂无收货地址">
              <el-table-column prop="receiverName" label="收货人" width="90" />
              <el-table-column prop="receiverPhone" label="手机号" width="120" />
              <el-table-column label="地址" min-width="200">
                <template #default="{ row }">{{ addressText(row) }}</template>
              </el-table-column>
              <el-table-column label="默认" width="70">
                <template #default="{ row }">
                  <el-tag v-if="Number(row.isDefault) === 1" type="success" size="small">默认</el-tag>
                  <span v-else>-</span>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <div class="detail-block">
            <h3 class="detail-title">最近订单</h3>
            <el-table :data="detail.orders" size="small" border empty-text="暂无订单">
              <el-table-column prop="orderNo" label="订单号" width="170" />
              <el-table-column label="金额" width="100">
                <template #default="{ row }">{{ formatMoney(row.payAmount) }}</template>
              </el-table-column>
              <el-table-column label="状态" width="110">
                <template #default="{ row }">
                  <span class="order-status" :class="statusClass(row.status)">
                    {{ statusLabel(row.status) }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="下单时间" width="150">
                <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
              </el-table-column>
              <el-table-column label="操作" width="90">
                <template #default="{ row }">
                  <el-button link type="primary" @click="goOrder(row)">查看订单</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getUserDetail, listUsers, updateUser } from '@/api/user'
import { formatDateTime, formatMoney, maskPhone } from '@/utils/format'
import { statusClass, statusLabel } from '@/utils/orderStatus'

const router = useRouter()

const list = ref([])
const total = ref(0)
const loading = ref(false)

const query = reactive({
  phone: '',
  dateRange: [],
  page: 1,
  size: 20
})

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)
const showFullPhone = ref(false)

const editVisible = ref(false)
const editLoading = ref(false)
const saving = ref(false)
const editForm = reactive({
  id: null,
  phone: '',
  nickname: '',
  statusFlag: 1
})

function userOrderCount(row) {
  return Number(row.orderCount ?? row.orderNum ?? row.orders ?? 0)
}

function userTotalAmount(row) {
  return row.totalAmount ?? row.totalConsume ?? row.consumeAmount ?? 0
}

function lastOrderTime(row) {
  return row.lastOrderAt || row.lastOrderTime || ''
}

function addressText(row) {
  const prefix = [row.province, row.city, row.district].filter(Boolean).join('')
  return `${prefix}${row.detail || ''}` || '-'
}

function timeParam(date, endOfDay) {
  if (!date) return undefined
  return `${date} ${endOfDay ? '23:59:59' : '00:00:00'}`
}

async function fetchList() {
  loading.value = true
  try {
    const range = query.dateRange || []
    const data = await listUsers({
      phone: query.phone || undefined,
      startTime: timeParam(range[0], false),
      endTime: timeParam(range[1], true),
      page: query.page,
      size: query.size
    })
    list.value = data.list || []
    total.value = data.total || 0
  } catch (e) {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.page = 1
  fetchList()
}

function handleReset() {
  query.phone = ''
  query.dateRange = []
  query.page = 1
  fetchList()
}

function normalizeDetail(data) {
  const basic = (data && (data.user || data.baseInfo)) || data || {}
  return {
    basic,
    addresses: (data && (data.addresses || data.addressList)) || basic.addresses || [],
    orders: (data && (data.orders || data.recentOrders)) || basic.orders || []
  }
}

async function openEdit(row) {
  editForm.id = row.id
  editForm.phone = row.phone
  editForm.nickname = row.nickname || ''
  editForm.statusFlag = Number(row.status ?? 1)
  editVisible.value = true
}

async function handleSaveEdit() {
  saving.value = true
  try {
    await updateUser(editForm.id, {
      nickname: editForm.nickname || null,
      status: editForm.statusFlag
    })
    ElMessage.success('保存成功')
    editVisible.value = false
    fetchList()
  } catch (e) {
    // request 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function openDetail(row) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  showFullPhone.value = false
  try {
    const data = await getUserDetail(row.id)
    detail.value = normalizeDetail(data)
  } catch (e) {
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

function goOrder(order) {
  detailVisible.value = false
  router.push({ path: '/orders', query: { orderNo: order.orderNo } })
}

onMounted(fetchList)
</script>

<style scoped>
.user-detail {
  min-height: 200px;
}
.form-tip {
  font-size: 12px;
  color: #909399;
  margin-top: 4px;
  line-height: 1.4;
}
</style>
