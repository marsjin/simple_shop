<template>
  <div class="page">
    <div class="page-head">
      <h2>菜单维护</h2>
      <el-button type="primary" @click="openCreate(0)">
        <el-icon><Plus /></el-icon>
        <span>新增菜单</span>
      </el-button>
    </div>

    <el-card shadow="never">
      <el-table
        :data="menus"
        v-loading="loading"
        row-key="id"
        default-expand-all
        :tree-props="{ children: 'children' }"
      >
        <el-table-column label="菜单名称" min-width="180">
          <template #default="{ row }">
            <el-icon v-if="row.icon" class="menu-icon">
              <component :is="iconOf(row.icon)" />
            </el-icon>
            <span>{{ row.name }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.type === 'MENU' ? 'primary' : 'info'">
              {{ row.type === 'MENU' ? '菜单' : '按钮' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="path" label="路由路径" min-width="150" show-overflow-tooltip />
        <el-table-column prop="permission" label="权限标识" width="120" show-overflow-tooltip />
        <el-table-column prop="icon" label="图标" width="110" />
        <el-table-column prop="sort" label="排序" width="80" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
              {{ row.status === 1 ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openCreate(row.id)">添加子级</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog
      v-model="dialogVisible"
      :title="form.id ? '编辑菜单' : '新增菜单'"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="上级菜单">
          <el-tree-select
            v-model="form.parentId"
            :data="parentOptions"
            check-strictly
            :render-after-expand="false"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="菜单名称" prop="name">
          <el-input v-model="form.name" maxlength="32" show-word-limit />
        </el-form-item>
        <el-form-item label="类型" prop="type">
          <el-radio-group v-model="form.type">
            <el-radio value="MENU">菜单</el-radio>
            <el-radio value="BUTTON">按钮</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.type === 'MENU'" label="路由路径" prop="path">
          <el-input v-model="form.path" placeholder="如 /products" />
        </el-form-item>
        <el-form-item label="组件名称">
          <el-input v-model="form.component" placeholder="选填，如 Products" />
        </el-form-item>
        <el-form-item label="权限标识">
          <el-input v-model="form.permission" placeholder="如 product / order / role" />
          <div class="form-tip">用于接口鉴权，需与后端权限码一致</div>
        </el-form-item>
        <el-form-item label="图标">
          <el-select v-model="form.icon" clearable placeholder="请选择图标" style="width: 100%">
            <el-option v-for="opt in iconOptions" :key="opt.value" :label="opt.label" :value="opt.value">
              <el-icon class="menu-icon"><component :is="opt.component" /></el-icon>
              <span>{{ opt.label }}</span>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" :precision="0" controls-position="right" />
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
import {
  Avatar,
  Box,
  Document,
  Goods,
  Key,
  Menu as MenuIcon,
  Operation,
  Plus,
  Setting,
  Tickets,
  User
} from '@element-plus/icons-vue'
import { createMenu, deleteMenu, getMyMenus, listMenus, updateMenu } from '@/api/admin'
import { useAuthStore } from '@/stores/auth'

const authStore = useAuthStore()

const menus = ref([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const formRef = ref()

const iconOptions = [
  { value: 'Goods', label: '商品', component: Goods },
  { value: 'Menu', label: '菜单', component: MenuIcon },
  { value: 'Tickets', label: '订单', component: Tickets },
  { value: 'User', label: '用户', component: User },
  { value: 'Box', label: '库存', component: Box },
  { value: 'Setting', label: '设置', component: Setting },
  { value: 'Document', label: '文档', component: Document },
  { value: 'Avatar', label: '账号', component: Avatar },
  { value: 'Key', label: '权限', component: Key },
  { value: 'Operation', label: '维护', component: Operation }
]

const iconMap = Object.fromEntries(iconOptions.map((opt) => [opt.value, opt.component]))

function iconOf(name) {
  return iconMap[name] || MenuIcon
}

const createEmptyForm = () => ({
  id: null,
  parentId: 0,
  name: '',
  type: 'MENU',
  path: '',
  component: '',
  permission: '',
  icon: '',
  sort: 0,
  status: 1
})

const form = reactive(createEmptyForm())

const rules = {
  name: [{ required: true, message: '请填写菜单名称', trigger: 'blur' }],
  type: [{ required: true, message: '请选择类型', trigger: 'change' }],
  path: [
    {
      validator: (rule, value, callback) => {
        if (form.type === 'MENU' && !value) {
          callback(new Error('菜单类型必须填写路由路径'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

const parentOptions = computed(() => [
  { value: 0, label: '顶级菜单', children: toOptions(menus.value) }
])

function toOptions(nodes) {
  return (nodes || []).map((node) => {
    const option = { value: node.id, label: node.name }
    if (node.children && node.children.length) {
      option.children = toOptions(node.children)
    }
    return option
  })
}

async function fetchMenus() {
  loading.value = true
  try {
    menus.value = (await listMenus()) || []
  } catch (e) {
    menus.value = []
  } finally {
    loading.value = false
  }
}

async function refreshSidebar() {
  try {
    const data = await getMyMenus()
    authStore.setMenus(data || [])
  } catch (e) {
    // 侧边栏刷新失败不影响本次保存
  }
}

function openCreate(parentId) {
  Object.assign(form, createEmptyForm(), { parentId: parentId || 0 })
  dialogVisible.value = true
  if (formRef.value) formRef.value.clearValidate()
}

function openEdit(row) {
  Object.assign(form, createEmptyForm(), {
    id: row.id,
    parentId: row.parentId || 0,
    name: row.name,
    type: row.type || 'MENU',
    path: row.path || '',
    component: row.component || '',
    permission: row.permission || '',
    icon: row.icon || '',
    sort: Number(row.sort) || 0,
    status: Number(row.status)
  })
  dialogVisible.value = true
  if (formRef.value) formRef.value.clearValidate()
}

async function handleSave() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  const payload = {
    parentId: form.parentId || 0,
    name: form.name,
    type: form.type,
    path: form.type === 'MENU' ? form.path : '',
    component: form.component,
    permission: form.permission,
    icon: form.icon,
    sort: form.sort,
    status: form.status
  }
  saving.value = true
  try {
    if (form.id) {
      await updateMenu(form.id, payload)
    } else {
      await createMenu(payload)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    fetchMenus()
    refreshSidebar()
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    saving.value = false
  }
}

function handleDelete(row) {
  ElMessageBox.confirm(`确定删除菜单「${row.name}」吗？删除后相关角色将失去该菜单。`, '删除确认', {
    type: 'warning',
    confirmButtonText: '删除',
    cancelButtonText: '取消'
  })
    .then(async () => {
      await deleteMenu(row.id)
      ElMessage.success('删除成功')
      fetchMenus()
      refreshSidebar()
    })
    .catch(() => {})
}

onMounted(fetchMenus)
</script>

<style scoped>
.menu-icon {
  margin-right: 6px;
  vertical-align: -2px;
}
</style>
