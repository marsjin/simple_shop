<template>
  <div class="page">
    <div class="page-head">
      <h2>分类管理</h2>
      <el-button type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon>
        <span>新增分类</span>
      </el-button>
    </div>

    <el-card shadow="never">
      <div class="page-tip">
        分类最多三级；商品只能绑定最末级分类。前台导航只展示「前台展示」开启且状态正常的分类。
      </div>
      <el-table
        :data="list"
        v-loading="loading"
        row-key="id"
        default-expand-all
        :tree-props="{ children: 'children' }"
      >
        <el-table-column prop="name" label="名称" min-width="220" />
        <el-table-column label="层级" width="90">
          <template #default="{ row }">{{ row.level }} 级</template>
        </el-table-column>
        <el-table-column label="前台展示" width="110">
          <template #default="{ row }">
            <el-tag :type="Number(row.showInNav) === 1 ? 'success' : 'info'" size="small">
              {{ Number(row.showInNav) === 1 ? '展示' : '仅后台' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sort" label="排序" width="90" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="Number(row.status) === 1 ? 'success' : 'info'" size="small">
              {{ Number(row.status) === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="160">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog
      v-model="dialogVisible"
      :title="form.id ? '编辑分类' : '新增分类'"
      width="480px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="上级分类">
          <el-select v-model="form.parentId" placeholder="顶级分类" clearable style="width: 100%">
            <el-option label="顶级分类" :value="0" />
            <el-option
              v-for="item in parentOptions"
              :key="item.id"
              :label="`${'— '.repeat(item.level - 1)}${item.name}`"
              :value="item.id"
            />
          </el-select>
          <div class="form-tip">最多三级；编辑时不能移动到自己的子分类下</div>
        </el-form-item>
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" maxlength="32" show-word-limit placeholder="分类名称" />
        </el-form-item>
        <el-form-item label="排序" prop="sort">
          <el-input-number v-model="form.sort" :min="0" :precision="0" controls-position="right" />
          <span class="form-tip" style="margin-left: 8px">越小越靠前</span>
        </el-form-item>
        <el-form-item label="前台展示">
          <el-switch
            v-model="form.showInNav"
            :active-value="1"
            :inactive-value="0"
            active-text="进入商城导航"
            inactive-text="仅后台管理"
          />
          <div class="form-tip">新分类默认不进入前台导航，需要展示时再开启</div>
        </el-form-item>
        <el-form-item label="状态">
          <el-switch
            v-model="form.status"
            :active-value="1"
            :inactive-value="0"
            active-text="启用"
            inactive-text="停用"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="handleSave">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createCategory,
  deleteCategory,
  listCategories,
  updateCategory
} from '@/api/category'

const list = ref([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const formRef = ref()

const form = reactive({
  id: null,
  parentId: 0,
  name: '',
  sort: 0,
  showInNav: 0,
  status: 1
})

const rules = {
  name: [
    { required: true, message: '请输入分类名称', trigger: 'blur' },
    { min: 1, max: 32, message: '分类名称需 1-32 个字符', trigger: 'blur' }
  ],
  sort: [{ required: true, message: '请输入排序值', trigger: 'blur' }]
}

const parentOptions = computed(() => {
  const result = []
  const walk = (rows) => {
    ;(rows || []).forEach((row) => {
      if (Number(row.level) < 3 && row.id !== form.id) result.push(row)
      if (row.children && row.children.length) walk(row.children)
    })
  }
  walk(list.value)
  return result
})

async function fetchList() {
  loading.value = true
  try {
    const data = await listCategories()
    list.value = Array.isArray(data) ? data : data.list || []
  } catch (e) {
    list.value = []
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, {
    id: null,
    parentId: 0,
    name: '',
    sort: 0,
    showInNav: 0,
    status: 1
  })
  if (formRef.value) formRef.value.clearValidate()
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    parentId: Number(row.parentId) || 0,
    name: row.name,
    sort: Number(row.sort) || 0,
    showInNav: Number(row.showInNav) || 0,
    status: Number(row.status)
  })
  if (formRef.value) formRef.value.clearValidate()
  dialogVisible.value = true
}

async function handleSave() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  saving.value = true
  try {
    const payload = {
      parentId: Number(form.parentId) || 0,
      name: form.name,
      sort: form.sort,
      showInNav: form.showInNav,
      status: form.status
    }
    if (form.id) {
      await updateCategory(form.id, payload)
    } else {
      await createCategory(payload)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    fetchList()
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    saving.value = false
  }
}

function handleDelete(row) {
  ElMessageBox.confirm(`确定删除分类「${row.name}」吗？`, '删除确认', {
    type: 'warning',
    confirmButtonText: '删除',
    cancelButtonText: '取消'
  })
    .then(async () => {
      await deleteCategory(row.id)
      ElMessage.success('删除成功')
      fetchList()
    })
    .catch(() => {})
}

onMounted(fetchList)
</script>

<style scoped>
.page-tip {
  margin-bottom: 14px;
  padding: 10px 12px;
  background: #f4f8ff;
  border: 1px solid #d9e7ff;
  border-radius: 6px;
  font-size: 13px;
  color: #606266;
}
</style>
