<template>
  <div class="single-upload">
    <el-upload
      v-if="!modelValue"
      :show-file-list="false"
      :http-request="handleUpload"
      accept="image/jpeg,image/png,image/webp"
    >
      <div class="upload-box">
        <el-icon><Plus /></el-icon>
        <span>上传图片</span>
      </div>
    </el-upload>
    <div v-else class="preview-box">
      <el-image :src="modelValue" fit="cover" :preview-src-list="[modelValue]" preview-teleported />
      <span class="remove" @click="remove">删除</span>
    </div>
  </div>
</template>

<script setup>
import { Plus } from '@element-plus/icons-vue'
import { uploadFile } from '@/api/upload'

const props = defineProps({
  modelValue: { type: String, default: '' }
})
const emit = defineEmits(['update:modelValue'])

async function handleUpload(options) {
  try {
    const url = await uploadFile(options.file)
    emit('update:modelValue', url)
    options.onSuccess({ url })
  } catch (e) {
    options.onError(e)
  }
}

function remove() {
  emit('update:modelValue', '')
}
</script>
