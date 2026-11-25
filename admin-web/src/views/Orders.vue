<template>
  <div class="page">
    <div class="page-head">
      <h2>订单管理</h2>
      <el-button :loading="loading" @click="refreshAll()">
        <el-icon><Refresh /></el-icon>
        <span>刷新</span>
      </el-button>
    </div>

    <el-card shadow="never" class="filter-card orders-filter">
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
        <el-tab-pane v-for="tab in tabs" :key="tab.value" :name="tab.value">
          <template #label>
            <span class="tab-label">
              {{ tab.label }}
              <el-badge
                v-if="tabCount(tab.value) > 0"
                :value="tabCount(tab.value)"
                :max="99"
                class="tab-badge"
              />
            </span>
          </template>
        </el-tab-pane>
      </el-tabs>
      <el-form :inline="true" :model="query">
        <el-form-item label="订单号">
          <el-input
            v-model="query.orderNo"
            placeholder="订单号或后 6 位"
            clearable
            style="width: 200px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="收货人">
          <el-input
            v-model="query.receiver"
            placeholder="手机号或姓名"
            clearable
            style="width: 180px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="下单时间">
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
      <el-table
        :data="list"
        v-loading="loading"
        row-key="orderNo"
        class="order-table"
        @row-click="openDetail"
      >
        <el-table-column label="订单号" width="190">
          <template #default="{ row }">
            <span class="order-no">{{ row.orderNo }}</span>
          </template>
        </el-table-column>
        <el-table-column label="下单时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="商品摘要" min-width="200">
          <template #default="{ row }">{{ orderSummary(row) }}</template>
        </el-table-column>
        <el-table-column label="金额" width="110">
          <template #default="{ row }">{{ formatMoney(row.payAmount) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="150">
          <template #default="{ row }">
            <span class="order-status" :class="statusClass(row.status)">
              {{ statusLabel(row.status) }}
            </span>
            <el-tag
              v-if="row.cancelRequestedAt"
              size="small"
              type="warning"
              style="margin-left: 6px"
            >
              申请取消
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="收货人" width="150">
          <template #default="{ row }">
            <div>{{ row.receiverName }}</div>
            <div class="goods-sub">{{ row.receiverPhone }}</div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="openDetail(row)">详情</el-button>
            <el-button
              v-if="Number(row.status) === 1"
              link
              type="success"
              @click.stop="confirmPay(row)"
            >
              确认收款
            </el-button>
            <el-button
              v-if="Number(row.status) === 2"
              link
              type="success"
              @click.stop="openShip(row, 'ship')"
            >
              发货
            </el-button>
            <el-button
              v-if="Number(row.status) === 3"
              link
              type="primary"
              @click.stop="openShip(row, 'tracking')"
            >
              改单号
            </el-button>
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

    <el-drawer v-model="detailVisible" title="订单详情" size="760px">
      <div v-loading="detailLoading" class="order-detail">
        <template v-if="detail">
          <div class="detail-head">
            <div>
              <div class="detail-order-no">{{ detail.orderNo }}</div>
              <div class="detail-sub">下单时间 {{ formatDateTime(detail.createdAt) }}</div>
            </div>
            <span class="order-status" :class="statusClass(detail.status)">
              {{ statusLabel(detail.status) }}
            </span>
          </div>

          <div class="detail-block">
            <h3 class="detail-title">状态时间轴</h3>
            <el-timeline>
              <el-timeline-item
                v-for="(item, index) in timeline"
                :key="index"
                :timestamp="formatDateTime(item.time)"
                :type="item.type"
              >
                {{ item.text }}
              </el-timeline-item>
            </el-timeline>
          </div>

          <div class="detail-block">
            <h3 class="detail-title">收货信息</h3>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="收货人">{{ detail.receiverName }}</el-descriptions-item>
              <el-descriptions-item label="手机号">{{ detail.receiverPhone }}</el-descriptions-item>
              <el-descriptions-item label="收货地址" :span="2">
                {{ formatAddress(detail) }}
              </el-descriptions-item>
              <el-descriptions-item label="用户备注" :span="2">
                {{ detail.remark || '无' }}
              </el-descriptions-item>
            </el-descriptions>
          </div>

          <div class="detail-block">
            <h3 class="detail-title">商品明细</h3>
            <el-table :data="detail.items || []" size="small" border>
              <el-table-column label="商品" min-width="220">
                <template #default="{ row }">
                  <div class="goods-cell">
                    <el-image
                      v-if="row.productImage"
                      :src="row.productImage"
                      fit="cover"
                      :preview-src-list="[row.productImage]"
                      preview-teleported
                    />
                    <div v-else class="cover-placeholder" />
                    <div>
                      <div class="goods-name">{{ row.productName }}</div>
                      <div class="goods-sub">{{ row.specText || '默认规格' }}</div>
                    </div>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="单价" width="100">
                <template #default="{ row }">{{ formatMoney(row.price) }}</template>
              </el-table-column>
              <el-table-column prop="quantity" label="数量" width="70" />
              <el-table-column label="小计" width="110">
                <template #default="{ row }">{{ formatMoney(row.subtotal) }}</template>
              </el-table-column>
            </el-table>
          </div>

          <div class="detail-block">
            <h3 class="detail-title">金额明细</h3>
            <div class="amount-line">
              <span>商品小计</span>
              <span class="amount-value">{{ formatMoney(detail.goodsAmount) }}</span>
            </div>
            <div class="amount-line">
              <span>运费</span>
              <span class="amount-value">{{ formatMoney(detail.freightAmount) }}</span>
            </div>
            <div class="amount-line">
              <span>应付合计</span>
              <span class="amount-value amount-total">{{ formatMoney(detail.payAmount) }}</span>
            </div>
          </div>

          <div class="detail-block">
            <h3 class="detail-title">付款凭证</h3>
            <div class="proof-box">
              <el-image
                v-if="detail.proofUrl"
                :src="detail.proofUrl"
                class="proof-image"
                fit="cover"
                :preview-src-list="[detail.proofUrl]"
                preview-teleported
              />
              <div v-else class="proof-empty">用户未上传付款凭证</div>
              <div class="proof-meta">
                <div>支付方式：{{ detail.payMethod || 'OFFLINE' }}</div>
                <div>凭证上传时间：{{ formatDateTime(detail.proofUploadedAt) }}</div>
                <div v-if="detail.proofRejectReason" class="text-danger">
                  驳回原因：{{ detail.proofRejectReason }}
                </div>
                <div v-if="detail.paidAt">确认收款时间：{{ formatDateTime(detail.paidAt) }}</div>
                <div v-if="detail.payExpireAt">支付截止：{{ formatDateTime(detail.payExpireAt) }}</div>
              </div>
            </div>
          </div>

          <div v-if="detail.trackingNo || detail.shippedAt" class="detail-block">
            <h3 class="detail-title">物流信息</h3>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="物流公司">
                {{ detail.trackingCompany || '-' }}
              </el-descriptions-item>
              <el-descriptions-item label="物流单号">
                {{ detail.trackingNo || '-' }}
              </el-descriptions-item>
              <el-descriptions-item label="发货时间" :span="2">
                {{ formatDateTime(detail.shippedAt) }}
              </el-descriptions-item>
            </el-descriptions>
          </div>

          <div v-if="Number(detail.status) === 5 && detail.cancelReason" class="detail-block">
            <h3 class="detail-title">取消原因</h3>
            <div>{{ detail.cancelReason }}</div>
          </div>

          <div class="detail-block">
            <h3 class="detail-title">后台备注</h3>
            <el-input
              v-model="adminRemark"
              type="textarea"
              :rows="3"
              maxlength="255"
              show-word-limit
              placeholder="仅后台可见，用于记录沟通结果"
            />
            <div style="margin-top: 8px; text-align: right">
              <el-button size="small" type="primary" :loading="remarkSaving" @click="saveRemark">
                保存备注
              </el-button>
            </div>
          </div>

          <div class="action-bar">
            <el-button
              v-if="Number(detail.status) === 1"
              type="success"
              @click="confirmPay(detail)"
            >
              确认收款
            </el-button>
            <el-button
              v-if="Number(detail.status) === 1"
              type="warning"
              @click="openReject(detail)"
            >
              驳回凭证
            </el-button>
            <el-button
              v-if="Number(detail.status) === 2"
              type="primary"
              @click="openShip(detail, 'ship')"
            >
              发货
            </el-button>
            <el-button
              v-if="Number(detail.status) === 3"
              @click="openShip(detail, 'tracking')"
            >
              修改物流单号
            </el-button>
            <el-button
              v-if="[0, 1, 2].includes(Number(detail.status))"
              type="danger"
              plain
              @click="openCancel(detail)"
            >
              取消订单
            </el-button>
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="rejectVisible" title="驳回付款凭证" width="460px">
      <el-form label-width="88px">
        <el-form-item label="驳回原因" required>
          <el-input
            v-model="rejectReason"
            type="textarea"
            :rows="3"
            maxlength="100"
            show-word-limit
            placeholder="如：金额不符、截图不清晰"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitReject">确定驳回</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="shipVisible"
      :title="shipMode === 'ship' ? '发货' : '修改物流单号'"
      width="460px"
    >
      <el-form label-width="88px">
        <el-form-item label="物流公司" required>
          <el-input v-model="shipForm.trackingCompany" maxlength="20" placeholder="如：顺丰速运" />
        </el-form-item>
        <el-form-item label="物流单号" required>
          <el-input v-model="shipForm.trackingNo" maxlength="32" placeholder="6-32 位" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="shipVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitShip">
          {{ shipMode === 'ship' ? '确认发货' : '保存单号' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="cancelVisible" title="取消订单" width="460px">
      <el-form label-width="88px">
        <el-form-item label="取消原因" required>
          <el-input
            v-model="cancelReason"
            type="textarea"
            :rows="3"
            maxlength="100"
            show-word-limit
            placeholder="请填写取消原因，便于后续对账"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="cancelVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="submitCancel">确定取消订单</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import {
  cancelOrder,
  confirmPayment,
  getOrderCounts,
  getOrderDetail,
  listOrders,
  rejectProof,
  shipOrder,
  updateAdminRemark,
  updateTracking
} from '@/api/order'
import { formatAddress, formatDateTime, formatMoney } from '@/utils/format'
import { ORDER_STATUS, statusClass, statusLabel } from '@/utils/orderStatus'

const route = useRoute()

const tabs = [{ label: '全部', value: 'all' }].concat(
  ORDER_STATUS.map((item) => ({ label: item.label, value: String(item.value) }))
)

const activeTab = ref('all')
const counts = ref({})
const list = ref([])
const total = ref(0)
const loading = ref(false)

const query = reactive({
  orderNo: '',
  receiver: '',
  dateRange: [],
  page: 1,
  size: 10
})

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)
const adminRemark = ref('')
const remarkSaving = ref(false)

const submitting = ref(false)

const rejectVisible = ref(false)
const rejectReason = ref('')

const shipVisible = ref(false)
const shipMode = ref('ship')
const shipForm = reactive({ trackingCompany: '', trackingNo: '' })

const cancelVisible = ref(false)
const cancelReason = ref('')

const targetOrderNo = ref('')

const timeline = computed(() => {
  const data = detail.value
  if (!data) return []
  const items = [{ time: data.createdAt, text: '用户提交订单', type: 'primary' }]
  if (data.proofUploadedAt) {
    items.push({ time: data.proofUploadedAt, text: '用户上传付款凭证', type: 'warning' })
  }
  if (data.paidAt) {
    items.push({ time: data.paidAt, text: '管理员确认收款', type: 'success' })
  }
  if (data.shippedAt) {
    const extra = [data.trackingCompany, data.trackingNo].filter(Boolean).join(' ')
    items.push({ time: data.shippedAt, text: `订单已发货 ${extra}`.trim(), type: 'info' })
  }
  if (data.completedAt) {
    items.push({ time: data.completedAt, text: '订单已完成', type: 'success' })
  }
  if (data.cancelledAt) {
    items.push({
      time: data.cancelledAt,
      text: `订单已取消${data.cancelReason ? '：' + data.cancelReason : ''}`,
      type: 'danger'
    })
  }
  return items
})

function tabCount(value) {
  return Number(counts.value[value]) || 0
}

function orderSummary(row) {
  const items = row.items || []
  if (!items.length) return '-'
  const first = items[0]
  const totalQty = items.reduce((sum, item) => sum + (Number(item.quantity) || 0), 0)
  return `${first.productName || first.name || '商品'} 共 ${totalQty} 件`
}

function timeParam(date, endOfDay) {
  if (!date) return undefined
  return `${date} ${endOfDay ? '23:59:59' : '00:00:00'}`
}

async function fetchList() {
  loading.value = true
  try {
    const range = query.dateRange || []
    const data = await listOrders({
      status: activeTab.value === 'all' ? undefined : Number(activeTab.value),
      orderNo: query.orderNo || undefined,
      keyword: query.receiver || undefined,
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

async function fetchCounts() {
  try {
    const data = await getOrderCounts()
    const next = {}
    if (Array.isArray(data)) {
      data.forEach((value, index) => {
        next[String(index)] = Number(value) || 0
      })
    } else if (data && typeof data === 'object') {
      for (let i = 0; i < 6; i += 1) {
        next[String(i)] = Number(data[String(i)] ?? data[i] ?? 0) || 0
      }
    }
    const sum = Object.keys(next).reduce((acc, key) => acc + next[key], 0)
    next.all = Number((data && (data.all ?? data.total)) ?? sum) || 0
    counts.value = next
  } catch (e) {
    // 后端无统计接口时，按状态逐个查询 total
    try {
      const results = await Promise.all(
        ORDER_STATUS.map((item) => listOrders({ status: item.value, page: 1, size: 1 }))
      )
      const next = {}
      let sum = 0
      results.forEach((result, index) => {
        const count = Number(result.total) || 0
        next[String(ORDER_STATUS[index].value)] = count
        sum += count
      })
      next.all = sum
      counts.value = next
    } catch (err) {
      counts.value = {}
    }
  }
}

function handleSearch() {
  query.page = 1
  fetchList()
}

function handleReset() {
  query.orderNo = ''
  query.receiver = ''
  query.dateRange = []
  query.page = 1
  fetchList()
}

function handleTabChange() {
  query.page = 1
  fetchList()
}

function normalizeDetail(data) {
  if (!data) return null
  if (data.order) {
    return {
      ...data.order,
      items: data.items || data.order.items || [],
      user: data.user || data.order.user
    }
  }
  return { ...data, items: data.items || [] }
}

async function loadDetail(orderNo) {
  detailLoading.value = true
  try {
    const data = await getOrderDetail(orderNo)
    detail.value = normalizeDetail(data)
    adminRemark.value = (detail.value && detail.value.adminRemark) || ''
  } catch (e) {
    detailVisible.value = false
  } finally {
    detailLoading.value = false
  }
}

function openDetail(row) {
  detailVisible.value = true
  detail.value = null
  loadDetail(row.orderNo)
}

async function refreshAll(orderNo) {
  await Promise.all([fetchList(), fetchCounts()])
  if (orderNo && detailVisible.value && detail.value && detail.value.orderNo === orderNo) {
    await loadDetail(orderNo)
  }
}

function confirmPay(row) {
  const orderNo = row.orderNo
  ElMessageBox.confirm('确认已收到该订单款项？确认后订单进入待发货。', '确认收款', {
    type: 'warning',
    confirmButtonText: '确认收款',
    cancelButtonText: '取消'
  })
    .then(async () => {
      await confirmPayment(orderNo)
      ElMessage.success('已确认收款')
      refreshAll(orderNo)
    })
    .catch(() => {})
}

function openReject(row) {
  targetOrderNo.value = row.orderNo
  rejectReason.value = ''
  rejectVisible.value = true
}

async function submitReject() {
  const reason = rejectReason.value.trim()
  if (!reason) {
    ElMessage.warning('请填写驳回原因')
    return
  }
  submitting.value = true
  try {
    await rejectProof(targetOrderNo.value, reason)
    ElMessage.success('已驳回付款凭证')
    rejectVisible.value = false
    refreshAll(targetOrderNo.value)
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    submitting.value = false
  }
}

function openShip(row, mode) {
  targetOrderNo.value = row.orderNo
  shipMode.value = mode
  shipForm.trackingCompany = row.trackingCompany || ''
  shipForm.trackingNo = row.trackingNo || ''
  shipVisible.value = true
}

async function submitShip() {
  const company = shipForm.trackingCompany.trim()
  const trackingNo = shipForm.trackingNo.trim()
  if (!company) {
    ElMessage.warning('请填写物流公司')
    return
  }
  if (!trackingNo) {
    ElMessage.warning('请填写物流单号')
    return
  }
  submitting.value = true
  try {
    const payload = { trackingCompany: company, trackingNo }
    if (shipMode.value === 'ship') {
      await shipOrder(targetOrderNo.value, payload)
      ElMessage.success('已发货')
    } else {
      await updateTracking(targetOrderNo.value, payload)
      ElMessage.success('物流单号已更新')
    }
    shipVisible.value = false
    refreshAll(targetOrderNo.value)
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    submitting.value = false
  }
}

function openCancel(row) {
  targetOrderNo.value = row.orderNo
  cancelReason.value = ''
  cancelVisible.value = true
}

async function submitCancel() {
  const reason = cancelReason.value.trim()
  if (!reason) {
    ElMessage.warning('请填写取消原因')
    return
  }
  submitting.value = true
  try {
    await cancelOrder(targetOrderNo.value, reason)
    ElMessage.success('订单已取消')
    cancelVisible.value = false
    refreshAll(targetOrderNo.value)
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    submitting.value = false
  }
}

async function saveRemark() {
  if (!detail.value) return
  remarkSaving.value = true
  try {
    await updateAdminRemark(detail.value.orderNo, adminRemark.value)
    detail.value.adminRemark = adminRemark.value
    ElMessage.success('备注已保存')
    fetchList()
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    remarkSaving.value = false
  }
}

onMounted(async () => {
  const orderNo = route.query.orderNo ? String(route.query.orderNo) : ''
  if (orderNo) {
    query.orderNo = orderNo
  }
  await fetchList()
  fetchCounts()
  if (orderNo) {
    const row = list.value.find((item) => item.orderNo === orderNo)
    openDetail(row || { orderNo })
  }
})
</script>

<style scoped>
.orders-filter :deep(.el-tabs__header) {
  margin-bottom: 16px;
}

.orders-filter :deep(.el-tabs__content) {
  display: none;
}

.order-table :deep(.el-table__row) {
  cursor: pointer;
}

.order-no {
  font-family: Menlo, Consolas, monospace;
  font-size: 13px;
}

.order-detail {
  min-height: 240px;
  padding-bottom: 16px;
}

.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 24px;
}

.detail-order-no {
  font-size: 18px;
  font-weight: 600;
}

.detail-sub {
  margin-top: 6px;
  font-size: 12px;
  color: #909399;
}
</style>
