<template>
  <div class="page">
    <div class="page-head">
      <h2>库存管理</h2>
    </div>

    <el-card shadow="never" class="filter-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="商品/SKU">
          <el-input
            v-model="query.keyword"
            placeholder="商品名称 / SKU 编码 / 规格"
            clearable
            style="width: 220px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="低库存">
          <el-switch v-model="query.lowStock" active-text="仅看 ≤10" inactive-text="全部" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading">
        <el-table-column label="商品" min-width="220">
          <template #default="{ row }">
            <div class="product-cell">
              <el-image v-if="row.coverImage" :src="row.coverImage" fit="cover" class="thumb" />
              <div class="product-name">{{ row.productName }}</div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="规格" width="130">
          <template #default="{ row }">{{ row.specText || '默认规格' }}</template>
        </el-table-column>
        <el-table-column label="价格" width="100">
          <template #default="{ row }">{{ formatMoney(row.price) }}</template>
        </el-table-column>
        <el-table-column label="SKU 编码" width="140">
          <template #default="{ row }">{{ row.code || '-' }}</template>
        </el-table-column>
        <el-table-column label="可售库存" width="110">
          <template #default="{ row }">
            <span :class="{ 'text-danger': Number(row.stock) <= 0, 'text-warning': Number(row.stock) > 0 && Number(row.stock) <= 10 }">
              {{ row.stock }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openAdjust(row)">调整库存</el-button>
            <el-button link type="primary" @click="openLogs(row)">流水</el-button>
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

    <el-dialog v-model="adjustVisible" title="调整库存" width="480px" :close-on-click-modal="false">
      <el-form ref="adjustRef" :model="adjustForm" :rules="adjustRules" label-width="90px">
        <el-form-item label="商品">
          <div class="adjust-target">
            {{ currentRow?.productName }}（{{ currentRow?.specText || '默认规格' }}）
            <span class="muted">当前 {{ currentRow?.stock }} 件</span>
          </div>
        </el-form-item>
        <el-form-item label="变动类型" prop="type">
          <el-select v-model="adjustForm.type" style="width: 100%">
            <el-option label="入库" :value="2" />
            <el-option label="盘点调整" :value="5" />
            <el-option label="后台修正" :value="6" />
          </el-select>
        </el-form-item>
        <el-form-item label="调整后库存" prop="targetStock">
          <el-input-number
            v-model="adjustForm.targetStock"
            :min="0"
            :step="1"
            :precision="0"
            controls-position="right"
            style="width: 180px"
          />
          <div class="form-tip">
            当前 {{ currentRow?.stock ?? 0 }} 件 → 调整后 {{ adjustForm.targetStock ?? 0 }} 件（变动
            {{ changeQty > 0 ? '+' : '' }}{{ changeQty }}）
          </div>
        </el-form-item>
        <el-form-item label="调整原因" prop="remark">
          <el-input
            v-model="adjustForm.remark"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="必填，将写入库存流水"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitAdjust">确认调整</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="logsVisible" title="库存流水" size="760px">
      <div class="logs-head">
        <span>{{ currentRow?.productName }}（{{ currentRow?.specText || '默认规格' }}）</span>
        <el-select v-model="logType" clearable placeholder="全部类型" style="width: 140px" @change="fetchLogs">
          <el-option label="期初" :value="1" />
          <el-option label="入库" :value="2" />
          <el-option label="下单扣减" :value="3" />
          <el-option label="取消返还" :value="4" />
          <el-option label="盘点调整" :value="5" />
          <el-option label="后台修正" :value="6" />
        </el-select>
      </div>
      <el-table :data="logs" v-loading="logsLoading" size="small">
        <el-table-column label="时间" width="165">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="类型" width="100">
          <template #default="{ row }">{{ typeText(row.type) }}</template>
        </el-table-column>
        <el-table-column label="变动" width="80">
          <template #default="{ row }">
            <span :class="Number(row.changeQty) > 0 ? 'text-success' : 'text-danger'">
              {{ Number(row.changeQty) > 0 ? '+' : '' }}{{ row.changeQty }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="前 → 后" width="110">
          <template #default="{ row }">{{ row.beforeStock }} → {{ row.afterStock }}</template>
        </el-table-column>
        <el-table-column prop="bizNo" label="业务单号" min-width="150" show-overflow-tooltip />
        <el-table-column prop="operator" label="操作人" width="110" />
        <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="logPage"
          v-model:page-size="logSize"
          :total="logTotal"
          :page-sizes="[10, 20, 50]"
          background
          layout="total, sizes, prev, pager, next"
          @current-change="fetchLogs"
          @size-change="fetchLogs"
        />
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { adjustInventory, listInventoryLogs, listInventories } from '@/api/inventory'
import { formatDateTime, formatMoney } from '@/utils/format'

const list = ref([])
const total = ref(0)
const loading = ref(false)

const query = reactive({
  keyword: '',
  lowStock: false,
  page: 1,
  size: 20
})

const adjustVisible = ref(false)
const adjustRef = ref()
const adjustForm = reactive({ targetStock: 0, type: 2, remark: '' })
const adjustRules = {
  type: [{ required: true, message: '请选择变动类型', trigger: 'change' }],
  targetStock: [{ required: true, message: '请填写调整后库存', trigger: 'blur' }],
  remark: [{ required: true, message: '请填写调整原因', trigger: 'blur' }]
}
const currentRow = ref(null)
const saving = ref(false)

const changeQty = computed(() => {
  const current = Number(currentRow.value?.stock) || 0
  return (Number(adjustForm.targetStock) || 0) - current
})

const logsVisible = ref(false)
const logs = ref([])
const logsLoading = ref(false)
const logType = ref('')
const logPage = ref(1)
const logSize = ref(20)
const logTotal = ref(0)

const typeMap = {
  1: '期初',
  2: '入库',
  3: '下单扣减',
  4: '取消返还',
  5: '盘点调整',
  6: '后台修正'
}

function typeText(type) {
  return typeMap[type] || '-'
}

async function fetchList() {
  loading.value = true
  try {
    const data = await listInventories({
      keyword: query.keyword || undefined,
      lowStock: query.lowStock || undefined,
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
  query.keyword = ''
  query.lowStock = false
  query.page = 1
  fetchList()
}

function openAdjust(row) {
  currentRow.value = row
  adjustForm.targetStock = Number(row.stock) || 0
  adjustForm.type = 2
  adjustForm.remark = ''
  adjustVisible.value = true
  if (adjustRef.value) adjustRef.value.clearValidate()
}

async function submitAdjust() {
  try {
    await adjustRef.value.validate()
  } catch (e) {
    return
  }
  if (changeQty.value === 0) {
    ElMessage.warning('库存未变化，无需调整')
    return
  }
  saving.value = true
  try {
    await adjustInventory(currentRow.value.skuId, {
      changeQty: changeQty.value,
      type: adjustForm.type,
      remark: adjustForm.remark
    })
    ElMessage.success('库存已调整')
    adjustVisible.value = false
    fetchList()
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    saving.value = false
  }
}

function openLogs(row) {
  currentRow.value = row
  logType.value = ''
  logPage.value = 1
  logs.value = []
  logsVisible.value = true
  fetchLogs()
}

async function fetchLogs() {
  if (!currentRow.value) return
  logsLoading.value = true
  try {
    const data = await listInventoryLogs({
      skuId: currentRow.value.skuId,
      type: logType.value || undefined,
      page: logPage.value,
      size: logSize.value
    })
    logs.value = data.list || []
    logTotal.value = data.total || 0
  } catch (e) {
    logs.value = []
    logTotal.value = 0
  } finally {
    logsLoading.value = false
  }
}

onMounted(fetchList)
</script>

<style scoped>
.product-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.thumb {
  width: 42px;
  height: 42px;
  border-radius: 4px;
  flex: none;
}

.product-name {
  line-height: 1.4;
}

.adjust-target {
  display: flex;
  flex-direction: column;
  gap: 4px;
  line-height: 1.5;
}

.muted {
  color: #909399;
  font-size: 12px;
}

.logs-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  font-size: 14px;
  color: #303133;
}

.text-success {
  color: #2f9e66;
}

.text-warning {
  color: #d98b00;
}
</style>
