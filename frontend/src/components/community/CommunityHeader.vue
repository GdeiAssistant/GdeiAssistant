<script setup>
import { useRouter } from 'vue-router'
import PageBar from '@/components/ui/PageBar.vue'

const props = defineProps({
  /** 页面标题 */
  title: { type: String, default: '' },
  /** 所属模块的景物，与模块首页一致 */
  landmark: { type: String, default: '' },
  /** 返回目标路径，为空时由页面处理 back 事件 */
  backTo: { type: String, default: '/' },
  /** 是否显示返回按钮 */
  showBack: { type: Boolean, default: true }
})

const emit = defineEmits(['back'])
const router = useRouter()

function handleBack() {
  emit('back')
  if (props.backTo) router.push(props.backTo)
}
</script>

<template>
  <PageBar class="community-header" :title="title" :landmark="landmark" :back="showBack" @back="handleBack">
    <template v-if="$slots.right" #action><slot name="right" /></template>
  </PageBar>
</template>
