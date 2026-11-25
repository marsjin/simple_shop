<template>
  <div class="page">
    <div class="page-head">
      <h2>角色权限</h2>
      <el-button type="primary" @click="openCreate">
        <el-icon><Plus /></el-icon>
        <span>新增角色</span>
      </el-button>
    </div>

    <el-card shadow="never">
      <el-table :data="list" v-loading="loading">
        <el-table-column prop="name" label="角色名称" width="180" />
        <el-table-column prop="code" label="角色编码" width="180" />
        <el-table-column prop="remark" label="备注" min-width="200" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="Number(row.status) === 1 ? 'success' : 'info'" size="small">
              {{ Number(row.status) === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              link
              type="primary"
              :disabled="row.code === 'SUPER_ADMIN'"
              @click="handleDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog
      v-model="dialogVisible"
      :title="form.id ? '编辑角色' : '新增角色'"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="角色名称" prop="name">
          <el-input v-model="form.name" maxlength="32" placeholder="角色名称" />
        </el-form-item>
        <el-form-item label="角色编码" prop="code">
          <el-input
            v-model="form.code"
            maxlength="32"
            :disabled="form.builtIn"
            placeholder="如 OPERATOR，保存后建议不再修改"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch
            v-model="form.status"
            :active-value="1"
            :inactive-value="0"
            :disabled="form.builtIn"
            active-text="启用"
            inactive-text="停用"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="200" show-word-limit />
        </el-form-item>
        <el-form-item label="菜单权限">
          <div class="menu-box">
            <el-tree
              ref="menuTreeRef"
              :data="menuTree"
              node-key="id"
              show-checkbox
              default-expand-all
              :props="{ label: 'name', children: 'children' }"
            />
            <div class="form-tip">
              勾选后该角色可访问对应后台菜单与接口；超级管理员始终拥有全部权限。
            </div>
          </div>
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
import { nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import { createRole, deleteRole, listMenus, listRoles, updateRole } from '@/api/admin'

const list = ref([])
const loading = ref(false)
const saving = ref(false)
const menuTree = ref([])
const dialogVisible = ref(false)
const formRef = ref()
const menuTreeRef = ref()

const form = reactive({
  id: null,
  name: '',
  code: '',
  status: 1,
  remark: '',
  builtIn: false,
  menuIds: []
})

const rules = {
  name: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
  code: [{ required: true, message: '请输入角色编码', trigger: 'blur' }]
}

async function loadMenus() {
  try {
    menuTree.value = (await listMenus()) || []
  } catch (e) {
    menuTree.value = []
  }
}

async function fetchList() {
  loading.value = true
  try {
    list.value = (await listRoles()) || []
  } catch (e) {
    list.value = []
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, {
    id: null,
    name: '',
    code: '',
    status: 1,
    remark: '',
    builtIn: false,
    menuIds: []
  })
  dialogVisible.value = true
  nextTick(() => {
    menuTreeRef.value && menuTreeRef.value.setCheckedKeys([])
    if (formRef.value) formRef.value.clearValidate()
  })
}

function openEdit(row) {
  Object.assign(form, {
    id: row.id,
    name: row.name,
    code: row.code,
    status: Number(row.status),
    remark: row.remark || '',
    builtIn: row.code === 'SUPER_ADMIN',
    menuIds: [...(row.menuIds || [])]
  })
  dialogVisible.value = true
  nextTick(() => {
    menuTreeRef.value && menuTreeRef.value.setCheckedKeys(form.menuIds)
    if (formRef.value) formRef.value.clearValidate()
  })
}

async function handleSave() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  const menuIds = menuTreeRef.value
    ? [...menuTreeRef.value.getCheckedKeys(), ...menuTreeRef.value.getHalfCheckedKeys()]
    : []
  const payload = {
    name: form.name,
    code: form.code,
    status: form.status,
    remark: form.remark,
    menuIds
  }
  saving.value = true
  try {
    if (form.id) {
      await updateRole(form.id, payload)
    } else {
      await createRole(payload)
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
  ElMessageBox.confirm(`确定删除角色「${row.name}」吗？`, '删除确认', {
    type: 'warning',
    confirmButtonText: '删除',
    cancelButtonText: '取消'
  })
    .then(async () => {
      await deleteRole(row.id)
      ElMessage.success('删除成功')
      fetchList()
    })
    .catch(() => {})
}

onMounted(() => {
  loadMenus()
  fetchList()
})
</script>

<style scoped>
.menu-box {
  width: 100%;
  max-height: 300px;
  overflow-y: auto;
  padding: 8px 10px;
  border: 1px solid #dcdfe6;
  border-radius: 6px;
}
</style>
