<script setup>
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { formatPrice, stockClass, stockText } from '@/utils/format'

const props = defineProps({
  product: { type: Object, required: true }
})

const router = useRouter()
const cover = computed(() => props.product.coverImage || '')
const firstChar = computed(() => (props.product.name || '商').slice(0, 1))

function open() {
  router.push(`/product/${props.product.id}`)
}
</script>

<template>
  <div class="product-card pressable" @click="open">
    <div class="thumb">
      <img v-if="cover" :src="cover" :alt="product.name" class="thumb-img" />
      <div v-else class="img-ph thumb-img">{{ firstChar }}</div>
    </div>
    <div class="info">
      <div class="name">{{ product.name }}</div>
      <div class="meta">
        <span class="price"><span class="price-symbol">¥</span>{{ formatPrice(product.price) }}</span>
        <span :class="['stock', stockClass(product.stock)]">{{ stockText(product.stock) }}</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.product-card {
  background: #fff;
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--line);
}

.thumb {
  width: 100%;
  aspect-ratio: 1 / 1;
  background: #eff1f0;
}

.thumb-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 34px;
}

.info {
  padding: 8px 10px 10px;
}

.name {
  font-size: 13px;
  line-height: 1.45;
  height: 38px;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.meta {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-top: 6px;
  gap: 4px;
}

.price {
  font-size: 16px;
}

.stock {
  font-size: 11px;
  white-space: nowrap;
}
</style>
