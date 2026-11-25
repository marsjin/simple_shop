<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { createAddress, getAddress, getAddresses, updateAddress } from '@/api/address'

const route = useRoute()
const router = useRouter()
const id = computed(() => route.params.id || '')
const isEdit = computed(() => Boolean(id.value))

const form = ref({
  receiverName: '',
  receiverPhone: '',
  province: '',
  city: '',
  district: '',
  detail: '',
  isDefault: false
})
const saving = ref(false)
const loading = ref(false)

async function loadDetail() {
  loading.value = true
  try {
    const detail = await getAddress(id.value)
    if (detail) {
      form.value = {
        receiverName: detail.receiverName || '',
        receiverPhone: detail.receiverPhone || '',
        province: detail.province || '',
        city: detail.city || '',
        district: detail.district || '',
        detail: detail.detail || '',
        isDefault: Number(detail.isDefault) === 1
      }
    }
  } catch (e) {
    showToast('地址加载失败')
  } finally {
    loading.value = false
  }
}

// 新增时若还没有地址，自动设为默认
async function initCreate() {
  loading.value = true
  try {
    const all = await getAddresses().catch(() => [])
    if (Array.isArray(all) && all.length === 0) form.value.isDefault = true
  } finally {
    loading.value = false
  }
}

function validate() {
  const f = form.value
  const name = f.receiverName.trim()
  if (name.length < 2 || name.length > 20) return '收货人需 2-20 字'
  if (!/^1\d{10}$/.test(f.receiverPhone.trim())) return '请输入 11 位手机号'
  if (!f.province.trim() || !f.city.trim() || !f.district.trim()) return '请填写完整的省市区'
  const detail = f.detail.trim()
  if (detail.length < 5 || detail.length > 100) return '详细地址需 5-100 字'
  return ''
}

async function save() {
  const message = validate()
  if (message) {
    showToast(message)
    return
  }
  const payload = {
    receiverName: form.value.receiverName.trim(),
    receiverPhone: form.value.receiverPhone.trim(),
    province: form.value.province.trim(),
    city: form.value.city.trim(),
    district: form.value.district.trim(),
    detail: form.value.detail.trim(),
    isDefault: form.value.isDefault ? 1 : 0
  }
  saving.value = true
  try {
    if (isEdit.value) await updateAddress(id.value, payload)
    else await createAddress(payload)
    showToast('已保存')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    if (redirect) router.replace(redirect)
    else router.replace('/addresses')
  } catch (e) {
    // 错误提示已由请求层处理
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  if (isEdit.value) loadDetail()
  else initCreate()
})
</script>

<template>
  <div class="page address-edit">
    <van-nav-bar
      :title="isEdit ? '编辑地址' : '新增地址'"
      left-arrow
      fixed
      placeholder
      @click-left="router.back()"
    />

    <div v-if="loading" class="loading muted">加载中...</div>

    <template v-else>
      <van-cell-group inset class="form">
        <van-field v-model="form.receiverName" label="收货人" placeholder="请输入收货人姓名" maxlength="20" />
        <van-field
          v-model="form.receiverPhone"
          label="手机号"
          type="tel"
          placeholder="请输入 11 位手机号"
          maxlength="11"
        />
        <van-field v-model="form.province" label="省" placeholder="如 广东省" maxlength="20" />
        <van-field v-model="form.city" label="市" placeholder="如 深圳市" maxlength="20" />
        <van-field v-model="form.district" label="区/县" placeholder="如 南山区" maxlength="20" />
        <van-field
          v-model="form.detail"
          label="详细地址"
          type="textarea"
          rows="3"
          maxlength="100"
          show-word-limit
          placeholder="街道、门牌号、楼层等，5-100 字"
        />
        <van-cell title="设为默认地址" center>
          <template #right-icon>
            <van-switch v-model="form.isDefault" size="20px" active-color="#1f5f4f" />
          </template>
        </van-cell>
      </van-cell-group>

      <div class="tip muted">收货人 2-20 字，手机号 11 位，详细地址 5-100 字</div>

      <div class="save-wrap">
        <van-button block round type="primary" :loading="saving" @click="save">保存</van-button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.address-edit {
  background: #fff;
}

.loading {
  padding: 60px 0;
  text-align: center;
}

.form {
  margin-top: 12px;
  border-radius: 12px;
  overflow: hidden;
}

.tip {
  padding: 10px 22px;
  font-size: 12px;
}

.save-wrap {
  padding: 18px 16px;
}
</style>
