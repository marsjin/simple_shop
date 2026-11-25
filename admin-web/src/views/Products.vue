<template>
  <div class="page">
    <div class="page-head">
      <h2>商品管理</h2>
      <el-button type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon>
        <span>新增商品</span>
      </el-button>
    </div>

    <el-card shadow="never" class="filter-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="名称">
          <el-input
            v-model="query.keyword"
            placeholder="商品名称关键字"
            clearable
            style="width: 200px"
            @keyup.enter="handleSearch"
          />
        </el-form-item>
        <el-form-item label="分类">
          <el-select v-model="query.categoryId" placeholder="全部分类" clearable style="width: 170px">
            <el-option v-for="c in leafCategories" :key="c.id" :label="c.fullName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
            <el-option label="上架" :value="1" />
            <el-option label="下架" :value="0" />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading" row-key="id">
        <el-table-column label="封面" width="88">
          <template #default="{ row }">
            <el-image
              v-if="row.coverImage"
              :src="row.coverImage"
              fit="cover"
              class="cover"
              :preview-src-list="previewImages(row)"
              preview-teleported
            />
            <div v-else class="cover-placeholder" />
          </template>
        </el-table-column>
        <el-table-column prop="name" label="名称" min-width="200" show-overflow-tooltip />
        <el-table-column label="分类" width="200" show-overflow-tooltip>
          <template #default="{ row }">{{ categoryName(row.categoryId) }}</template>
        </el-table-column>
        <el-table-column label="价格" width="110">
          <template #default="{ row }">{{ formatMoney(row.price) }}</template>
        </el-table-column>
        <el-table-column label="库存" width="90">
          <template #default="{ row }">
            <span :class="{ 'text-danger': Number(row.stock) <= 0 }">{{ row.stock }}</span>
          </template>
        </el-table-column>
        <el-table-column label="规格数" width="90">
          <template #default="{ row }">{{ (row.skus || []).length }}</template>
        </el-table-column>
        <el-table-column prop="sales" label="销量" width="80" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="Number(row.status) === 1 ? 'success' : 'info'" size="small">
              {{ Number(row.status) === 1 ? '上架' : '下架' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.updatedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="toggleStatus(row)">
              {{ Number(row.status) === 1 ? '下架' : '上架' }}
            </el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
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

    <el-drawer
      v-model="drawerVisible"
      :title="form.id ? '编辑商品' : '新增商品'"
      size="720px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="商品名称" prop="name">
          <el-input v-model="form.name" maxlength="60" show-word-limit placeholder="2-60 个字符" />
        </el-form-item>
        <el-form-item label="商品分类" prop="categoryId">
          <el-select v-model="form.categoryId" placeholder="请选择末级分类" style="width: 100%">
            <el-option v-for="c in leafCategories" :key="c.id" :label="c.fullName" :value="c.id" />
          </el-select>
          <div v-if="!leafCategories.length" class="form-tip">
            暂无末级分类，请先到分类管理创建
          </div>
        </el-form-item>
        <el-form-item label="商品图片">
          <el-upload
            v-model:file-list="fileList"
            list-type="picture-card"
            :http-request="handleUpload"
            :on-success="handleUploadSuccess"
            :limit="9"
            accept="image/jpeg,image/png,image/webp"
          >
            <el-icon><Plus /></el-icon>
          </el-upload>
          <div class="form-tip">最多 9 张，第一张作为列表封面，单张不超过 5MB</div>
        </el-form-item>
        <el-form-item label="规格">
          <el-radio-group v-model="form.specType" @change="handleSpecTypeChange">
            <el-radio :value="0">无规格</el-radio>
            <el-radio :value="1">多规格</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.specType === 1" label="规格项">
          <div class="spec-list">
            <el-tag
              v-for="(opt, index) in form.specOptions"
              :key="`${opt}-${index}`"
              closable
              @close="removeSpecOption(index)"
            >
              {{ opt }}
            </el-tag>
            <el-input
              v-if="specInputVisible"
              ref="specInputRef"
              v-model="specInput"
              size="small"
              style="width: 130px"
              placeholder="回车确认"
              @keyup.enter="confirmSpec"
              @blur="confirmSpec"
            />
            <el-button v-else size="small" @click="showSpecInput">+ 添加规格项</el-button>
          </div>
          <div class="form-tip">每个规格项对应一条 SKU，可分别设置价格与库存</div>
        </el-form-item>

        <el-form-item label="SKU 设置">
          <div class="sku-box">
            <el-table :data="form.skus" size="small" row-key="key" border>
              <el-table-column label="规格" width="120">
                <template #default="{ row }">
                  {{ row.specText || '默认规格' }}
                </template>
              </el-table-column>
              <el-table-column label="价格（元）" width="150">
                <template #default="{ row }">
                  <el-input-number
                    v-model="row.price"
                    :min="0.01"
                    :precision="2"
                    :step="1"
                    :controls="false"
                    style="width: 120px"
                  />
                </template>
              </el-table-column>
              <el-table-column label="库存" width="130">
                <template #default="{ row }">
                  <el-input-number
                    v-model="row.stock"
                    :min="0"
                    :precision="0"
                    :step="1"
                    :controls="false"
                    style="width: 100px"
                  />
                </template>
              </el-table-column>
              <el-table-column label="编码" min-width="120">
                <template #default="{ row }">
                  <el-input v-model="row.code" maxlength="64" placeholder="选填" />
                </template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-switch v-model="row.status" :active-value="1" :inactive-value="0" />
                </template>
              </el-table-column>
            </el-table>
            <div class="form-tip">
              编辑已有商品时，库存变化会记录一条「后台修正」流水；已有订单的规格不可删除。
            </div>
          </div>
        </el-form-item>

        <el-form-item label="商品描述">
          <el-input
            v-model="form.description"
            type="textarea"
            :rows="5"
            maxlength="5000"
            show-word-limit
            placeholder="商品图文说明"
          />
        </el-form-item>
        <el-form-item label="上架状态">
          <el-switch
            v-model="form.status"
            :active-value="1"
            :inactive-value="0"
            active-text="上架"
            inactive-text="下架"
          />
        </el-form-item>
        <el-form-item label="售罄隐藏">
          <el-switch
            v-model="form.soldOutHidden"
            :active-value="1"
            :inactive-value="0"
            active-text="售罄后自动隐藏"
            inactive-text="售罄后仍展示"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <div class="drawer-footer">
          <el-button @click="drawerVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { listCategories } from '@/api/category'
import {
  createProduct,
  deleteProduct,
  listProducts,
  updateProduct,
  updateProductStatus
} from '@/api/product'
import { uploadFile } from '@/api/upload'
import { formatDateTime, formatMoney } from '@/utils/format'

const categories = ref([])
const list = ref([])
const total = ref(0)
const loading = ref(false)
const saving = ref(false)

const query = reactive({
  keyword: '',
  categoryId: '',
  status: '',
  page: 1,
  size: 20
})

const drawerVisible = ref(false)
const formRef = ref()
const fileList = ref([])
const specInputVisible = ref(false)
const specInput = ref('')
const specInputRef = ref()

let skuKey = 1

function newSku(specText = '') {
  return {
    key: `new-${skuKey++}`,
    id: null,
    specText,
    price: null,
    stock: 0,
    code: '',
    status: 1
  }
}

const createEmptyForm = () => ({
  id: null,
  name: '',
  categoryId: '',
  description: '',
  specType: 0,
  specOptions: [],
  status: 0,
  soldOutHidden: 1,
  skus: [newSku('')]
})

const form = reactive(createEmptyForm())

const rules = {
  name: [
    { required: true, message: '请输入商品名称', trigger: 'blur' },
    { min: 2, max: 60, message: '商品名称需 2-60 个字符', trigger: 'blur' }
  ],
  categoryId: [{ required: true, message: '请选择商品分类', trigger: 'change' }]
}

const categoryMap = computed(() => {
  const map = {}
  const walk = (rows, trail) => {
    ;(rows || []).forEach((item) => {
      const nextTrail = [...trail, item.name]
      map[item.id] = nextTrail.join(' / ')
      if (item.children) walk(item.children, nextTrail)
    })
  }
  walk(categories.value, [])
  return map
})

const leafCategories = computed(() => {
  const result = []
  const walk = (rows, trail) => {
    ;(rows || []).forEach((item) => {
      const nextTrail = [...trail, item.name]
      if (!item.children || !item.children.length) {
        result.push({ ...item, fullName: nextTrail.join(' / ') })
      } else {
        walk(item.children, nextTrail)
      }
    })
  }
  walk(categories.value, [])
  return result
})

function categoryName(id) {
  return categoryMap.value[id] || '-'
}

function parseArray(value) {
  if (Array.isArray(value)) return value
  if (typeof value === 'string' && value) {
    try {
      const arr = JSON.parse(value)
      return Array.isArray(arr) ? arr : []
    } catch (e) {
      return []
    }
  }
  return []
}

function previewImages(row) {
  const images = parseArray(row.images)
  if (images.length) return images
  return row.coverImage ? [row.coverImage] : []
}

async function loadCategories() {
  try {
    const data = await listCategories()
    categories.value = Array.isArray(data) ? data : data.list || []
  } catch (e) {
    categories.value = []
  }
}

async function fetchList() {
  loading.value = true
  try {
    const data = await listProducts({
      keyword: query.keyword || undefined,
      categoryId: query.categoryId || undefined,
      status: query.status === '' || query.status === null ? undefined : query.status,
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
  query.categoryId = ''
  query.status = ''
  query.page = 1
  fetchList()
}

function resetForm() {
  Object.assign(form, createEmptyForm())
  fileList.value = []
  specInput.value = ''
  specInputVisible.value = false
  if (formRef.value) formRef.value.clearValidate()
}

function openCreate() {
  resetForm()
  drawerVisible.value = true
}

function openEdit(row) {
  const skus = (row.skus || []).map((sku) => ({
    key: `sku-${sku.id}`,
    id: sku.id,
    specText: sku.specText || '',
    price: Number(sku.price),
    stock: Number(sku.stock) || 0,
    code: sku.code || '',
    status: Number(sku.status)
  }))
  const options = skus.map((sku) => sku.specText).filter(Boolean)
  Object.assign(form, createEmptyForm(), {
    id: row.id,
    name: row.name,
    categoryId: row.categoryId,
    description: row.description || '',
    specType: options.length ? 1 : 0,
    specOptions: options,
    status: Number(row.status),
    soldOutHidden: Number(row.soldOutHidden),
    skus: skus.length ? skus : [newSku('')]
  })
  fileList.value = parseArray(row.images).map((url, index) => ({
    name: `image-${index + 1}`,
    url,
    status: 'success',
    uid: Date.now() + index
  }))
  if (formRef.value) formRef.value.clearValidate()
  drawerVisible.value = true
}

function handleSpecTypeChange(value) {
  if (value === 0) {
    form.specOptions = []
    form.skus = [newSku('')]
  } else if (!form.skus.length) {
    form.skus = []
  }
}

function showSpecInput() {
  specInputVisible.value = true
  nextTick(() => specInputRef.value && specInputRef.value.focus())
}

function confirmSpec() {
  const value = specInput.value.trim()
  if (value && !form.specOptions.includes(value)) {
    form.specOptions.push(value)
    form.skus.push(newSku(value))
  }
  specInput.value = ''
  specInputVisible.value = false
}

function removeSpecOption(index) {
  const option = form.specOptions[index]
  form.specOptions.splice(index, 1)
  form.skus = form.skus.filter((sku) => sku.specText !== option)
}

async function handleUpload(options) {
  try {
    const url = await uploadFile(options.file)
    options.onSuccess({ url })
  } catch (e) {
    options.onError(e)
  }
}

function handleUploadSuccess(response, file) {
  file.url = (response && response.url) || ''
}

function validateSkus() {
  if (!form.skus.length) {
    ElMessage.error('请至少设置一个 SKU')
    return false
  }
  if (form.specType === 1 && !form.specOptions.length) {
    ElMessage.error('请至少添加一个规格项')
    return false
  }
  for (const sku of form.skus) {
    if (!sku.price || Number(sku.price) <= 0) {
      ElMessage.error(`规格「${sku.specText || '默认规格'}」请填写大于 0 的价格`)
      return false
    }
  }
  return true
}

async function handleSave() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  if (!validateSkus()) return
  const images = fileList.value.map((file) => file.url).filter(Boolean)
  const payload = {
    name: form.name,
    categoryId: form.categoryId,
    images,
    coverImage: images[0] || '',
    description: form.description,
    specType: form.specType,
    specOptions: form.specType === 0 ? [] : form.specOptions,
    status: form.status,
    soldOutHidden: form.soldOutHidden,
    skus: form.skus.map((sku) => ({
      id: sku.id,
      specText: sku.specText || '',
      price: Number(sku.price),
      stock: Number(sku.stock) || 0,
      code: sku.code || '',
      status: Number(sku.status)
    }))
  }
  saving.value = true
  try {
    if (form.id) {
      await updateProduct(form.id, payload)
    } else {
      await createProduct(payload)
    }
    ElMessage.success('保存成功')
    drawerVisible.value = false
    fetchList()
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    saving.value = false
  }
}

async function toggleStatus(row) {
  const next = Number(row.status) === 1 ? 0 : 1
  try {
    await updateProductStatus(row.id, next)
    ElMessage.success(next === 1 ? '已上架' : '已下架')
    fetchList()
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  }
}

function handleDelete(row) {
  ElMessageBox.confirm(`确定删除商品「${row.name}」吗？删除后不可恢复。`, '删除确认', {
    type: 'warning',
    confirmButtonText: '删除',
    cancelButtonText: '取消'
  })
    .then(async () => {
      await deleteProduct(row.id)
      ElMessage.success('删除成功')
      if (list.value.length === 1 && query.page > 1) query.page -= 1
      fetchList()
    })
    .catch(() => {})
}

onMounted(() => {
  loadCategories()
  fetchList()
})
</script>

<style scoped>
.sku-box {
  width: 100%;
}

.spec-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}
</style>
