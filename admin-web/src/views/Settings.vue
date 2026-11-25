<template>
  <div class="page">
    <div class="page-head">
      <h2>店铺设置</h2>
    </div>

    <el-card shadow="never" v-loading="loading" class="settings-card">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="150px">
        <el-divider content-position="left">基础信息</el-divider>
        <el-form-item label="店铺名称" prop="shopName">
          <el-input v-model="form.shopName" maxlength="64" show-word-limit style="width: 360px" />
        </el-form-item>
        <el-form-item label="客服联系方式" prop="serviceContact">
          <el-input v-model="form.serviceContact" maxlength="64" style="width: 360px" placeholder="如：微信：simple_shop_kf" />
        </el-form-item>

        <el-divider content-position="left">运费规则</el-divider>
        <el-form-item label="运费类型">
          <el-radio-group v-model="form.freightType">
            <el-radio :value="0">全店包邮</el-radio>
            <el-radio :value="1">固定运费</el-radio>
            <el-radio :value="2">满额包邮</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="form.freightType === 1" label="固定运费">
          <el-input-number
            v-model="form.freightFixed"
            :min="0"
            :precision="2"
            :step="1"
            controls-position="right"
            style="width: 180px"
          />
          <span class="form-tip" style="margin-left: 8px">元</span>
        </el-form-item>
        <el-form-item v-if="form.freightType === 2" label="满额包邮门槛">
          <el-input-number
            v-model="form.freightFreeThreshold"
            :min="0"
            :precision="2"
            :step="10"
            controls-position="right"
            style="width: 180px"
          />
          <span class="form-tip" style="margin-left: 8px">元，商品小计达到该金额免运费</span>
        </el-form-item>

        <el-divider content-position="left">收款信息</el-divider>
        <el-form-item label="微信收款码">
          <ImageUploader v-model="form.wechatQr" />
        </el-form-item>
        <el-form-item label="支付宝收款码">
          <ImageUploader v-model="form.alipayQr" />
        </el-form-item>
        <el-form-item label="收款账号说明">
          <el-input
            v-model="form.payAccountText"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            style="width: 480px"
            placeholder="如：请转账时在备注中填写订单号后 6 位"
          />
        </el-form-item>

        <el-divider content-position="left">交易规则</el-divider>
        <el-form-item label="支付超时时间">
          <el-input-number
            v-model="form.payTimeoutMinutes"
            :min="1"
            :precision="0"
            controls-position="right"
            style="width: 180px"
          />
          <span class="form-tip" style="margin-left: 8px">分钟，超时自动取消订单</span>
        </el-form-item>
        <el-form-item label="自动确认收货">
          <el-input-number
            v-model="form.autoCompleteDays"
            :min="1"
            :precision="0"
            controls-position="right"
            style="width: 180px"
          />
          <span class="form-tip" style="margin-left: 8px">天，发货后超时自动完成</span>
        </el-form-item>

        <el-form-item>
          <el-button type="primary" :loading="saving" @click="handleSave">保存设置</el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import ImageUploader from '@/components/ImageUploader.vue'
import { getSettings, updateSettings } from '@/api/settings'

const formRef = ref()
const loading = ref(false)
const saving = ref(false)

const form = reactive({
  shopName: '',
  freightType: 0,
  freightFixed: 0,
  freightFreeThreshold: 0,
  wechatQr: '',
  alipayQr: '',
  payAccountText: '',
  serviceContact: '',
  payTimeoutMinutes: 30,
  autoCompleteDays: 10
})

const rules = {
  shopName: [{ required: true, message: '请输入店铺名称', trigger: 'blur' }]
}

async function fetchSettings() {
  loading.value = true
  try {
    const data = await getSettings()
    const settings = (data && (data.settings || data)) || {}
    Object.assign(form, {
      shopName: settings.shopName || '',
      freightType: Number(settings.freightType) || 0,
      freightFixed: Number(settings.freightFixed) || 0,
      freightFreeThreshold: Number(settings.freightFreeThreshold) || 0,
      wechatQr: settings.wechatQr || '',
      alipayQr: settings.alipayQr || '',
      payAccountText: settings.payAccountText || '',
      serviceContact: settings.serviceContact || '',
      payTimeoutMinutes: Number(settings.payTimeoutMinutes) || 30,
      autoCompleteDays: Number(settings.autoCompleteDays) || 10
    })
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    loading.value = false
  }
}

async function handleSave() {
  try {
    await formRef.value.validate()
  } catch (e) {
    return
  }
  saving.value = true
  try {
    await updateSettings({ ...form })
    ElMessage.success('设置已保存')
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    saving.value = false
  }
}

onMounted(fetchSettings)
</script>

<style scoped>
.settings-card {
  max-width: 900px;
}

.settings-card :deep(.el-divider__text) {
  color: #303133;
  font-weight: 600;
}
</style>
