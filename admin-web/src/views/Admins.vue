<template>
  <div class="page">
    <div class="page-head">
      <h2>账号管理</h2>
      <el-button type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon>
        <span>新增管理员</span>
      </el-button>
    </div>

    <el-card shadow="never" class="filter-card">
      <el-form :inline="true" :model="query">
        <el-form-item label="关键字">
          <el-input
            v-model="query.keyword"
            placeholder="登录名 / 显示名"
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
      <el-table :data="list" v-loading="loading">
        <el-table-column prop="username" label="登录名" width="150" />
        <el-table-column prop="name" label="显示名" width="150" />
        <el-table-column label="角色" min-width="200">
          <template #default="{ row }">
            <el-tag v-for="name in row.roleNames" :key="name" size="small" class="role-tag">
              {{ name }}
            </el-tag>
            <span v-if="!row.roleNames || !row.roleNames.length" class="muted">未分配</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="Number(row.status) === 1 ? 'success' : 'danger'" size="small">
              {{ Number(row.status) === 1 ? '正常' : '禁用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近登录" width="170">
          <template #default="{ row }">{{ formatDateTime(row.lastLoginAt) || '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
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

    <el-dialog
      v-model="dialogVisible"
      :title="form.id ? '编辑管理员' : '新增管理员'"
      width="520px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="登录名" prop="username">
          <el-input v-model="form.username" :disabled="Boolean(form.id)" maxlength="32" placeholder="登录名" />
        </el-form-item>
        <el-form-item label="显示名">
          <el-input v-model="form.name" maxlength="32" placeholder="显示名" />
        </el-form-item>
        <el-form-item :label="form.id ? '重置密码' : '密码'" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            :placeholder="form.id ? '留空则不修改' : '至少 6 位'"
          />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.roleIds" multiple placeholder="请选择角色" style="width: 100%">
            <el-option v-for="role in roles" :key="role.id" :label="role.name" :value="role.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态">
          <el-switch
            v-model="form.status"
            :active-value="1"
            :inactive-value="0"
            active-text="正常"
            inactive-text="禁用"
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
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { createAdmin, deleteAdmin, listAdmins, listRoles, updateAdmin } from '@/api/admin'
import { formatDateTime } from '@/utils/format'

const list = ref([])
const total = ref(0)
const loading = ref(false)
const saving = ref(false)
const roles = ref([])
const dialogVisible = ref(false)
const formRef = ref()

const query = reactive({ keyword: '', page: 1, size: 20 })

const form = reactive({
  id: null,
  username: '',
  name: '',
  password: '',
  status: 1,
  roleIds: []
})

const rules = {
  username: [{ required: true, message: '请输入登录名', trigger: 'blur' }],
  password: [
    {
      validator: (rule, value, callback) => {
        if (!form.id && (!value || value.length < 6)) {
          callback(new Error('密码至少 6 位'))
        } else if (value && value.length < 6) {
          callback(new Error('密码至少 6 位'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

async function loadRoles() {
  try {
    roles.value = (await listRoles()) || []
  } catch (e) {
    roles.value = []
  }
}

async function fetchList() {
  loading.value = true
  try {
    const data = await listAdmins({
      keyword: query.keyword || undefined,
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
  query.page = 1
  fetchList()
}

function openCreate() {
  Object.assign(form, { id: null, username: '', name: '', password: '', status: 1, roleIds: [] })
  if (formRef.value) formRef.value.clearValidate()
  dialogVisible.value = true
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    username: row.username,
    name: row.name || '',
    password: '',
    status: Number(row.status),
    roleIds: [...(row.roleIds || [])]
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
      username: form.username,
      name: form.name,
      password: form.password || undefined,
      status: form.status,
      roleIds: form.roleIds
    }
    if (form.id) {
      await updateAdmin(form.id, payload)
    } else {
      await createAdmin(payload)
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
  ElMessageBox.confirm(`确定删除管理员「${row.username}」吗？`, '删除确认', {
    type: 'warning',
    confirmButtonText: '删除',
    cancelButtonText: '取消'
  })
    .then(async () => {
      await deleteAdmin(row.id)
      ElMessage.success('删除成功')
      if (list.value.length === 1 && query.page > 1) query.page -= 1
      fetchList()
    })
    .catch(() => {})
}

onMounted(() => {
  loadRoles()
  fetchList()
})
</script>

<style scoped>
.role-tag {
  margin-right: 6px;
  margin-bottom: 4px;
}

.muted {
  color: #909399;
  font-size: 13px;
}
</style>
