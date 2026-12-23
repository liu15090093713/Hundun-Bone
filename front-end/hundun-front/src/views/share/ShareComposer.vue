<script setup>
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Link, Picture, Promotion, VideoCamera } from '@element-plus/icons-vue'
import { publishShareAPI } from '@/api/share.js'
import ShareMediaUploader from '@/views/share/ShareMediaUploader.vue'

/**
 * 页内输入区：随手发文字、图片或视频。"分享链接"按钮只负责通知父组件打开弹窗。
 * published：发布成功后的新分享；compose-link：用户点了"分享链接"
 */
const emit = defineEmits(['published', 'compose-link'])

const TEXT_MAX = 2000

const text = ref('')
const posting = ref(false)
const media = ref([])
const uploaderRef = ref(null)
// 媒体还在上传时不能发布，等拿到 token 再提交
const uploaderBusy = ref(false)
const canPublish = computed(() => (
  (text.value.trim().length > 0 || media.value.length > 0)
  && !posting.value
  && !uploaderBusy.value
))

const publish = async () => {
  if (!canPublish.value) return
  posting.value = true
  try {
    const dto = { type: 2, content: text.value.trim() }
    // 纯文字贴保持原样，不带空的媒体字段
    if (media.value.length > 0) {
      dto.mediaTokens = media.value.map((m) => m.token)
    }
    const res = await publishShareAPI(dto)
    ElMessage.success('已发布')
    text.value = ''
    media.value = []
    emit('published', res.data)
  } catch (e) {
    // 错误提示（含新用户冷静期）由请求拦截器统一处理，保留已输入内容供重试
  } finally {
    posting.value = false
  }
}

// Ctrl/Cmd + 回车发布，与很多输入框的习惯一致
const onKeydown = (e) => {
  if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
    e.preventDefault()
    publish()
  }
}

// 在输入框里 Ctrl+V 粘贴截图
const onPaste = (e) => {
  uploaderRef.value?.handlePaste(e)
}
</script>

<template>
  <form class="forum-composer" @submit.prevent="publish">
    <label for="forum-composer-text">今天看到什么有意思的？</label>
    <textarea
      id="forum-composer-text"
      v-model="text"
      :maxlength="TEXT_MAX"
      placeholder="随手写两句，大家都能看到"
      @keydown="onKeydown"
      @paste="onPaste"
    ></textarea>
    <ShareMediaUploader
      ref="uploaderRef"
      v-model="media"
      :show-actions="false"
      :disabled="posting"
      @busy="uploaderBusy = $event"
    />
    <div class="forum-composer__row">
      <span v-if="text.length > TEXT_MAX * 0.8" class="forum-composer__count">{{ text.length }} / {{ TEXT_MAX }}</span>
      <button class="forum-btn forum-btn--ghost" type="button" :disabled="posting" @click="uploaderRef?.pickImages()">
        <el-icon><Picture /></el-icon>图片
      </button>
      <button class="forum-btn forum-btn--ghost" type="button" :disabled="posting" @click="uploaderRef?.pickVideos()">
        <el-icon><VideoCamera /></el-icon>视频
      </button>
      <button class="forum-btn forum-btn--ghost" type="button" @click="emit('compose-link')">
        <el-icon><Link /></el-icon>分享链接
      </button>
      <button class="forum-btn forum-btn--primary" type="submit" :disabled="!canPublish">
        <el-icon v-if="!posting"><Promotion /></el-icon>发布
      </button>
    </div>
  </form>
</template>
