<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Picture, VideoCamera } from '@element-plus/icons-vue'
import { deleteShareMediaAPI, uploadShareMediaAPI } from '@/api/share.js'

/**
 * 分享里的图片 / 视频选择与上传，发布框和弹窗共用。
 * 选中文件后立即上传，列表里保存的是后端返回的媒体信息（带 token）；
 * 发布或保存时由父组件把 token 带上，未发布的媒体 24 小时后自动清理。
 * 已发布过的媒体（existing=true）移除时只从列表拿掉，保存时由后端同步删除。
 */
const IMAGE = 1
const VIDEO = 2
const MAX_IMAGES = 9
const MAX_VIDEOS = 1
const MAX_IMAGE_BYTES = 10 * 1024 * 1024
const MAX_VIDEO_BYTES = 100 * 1024 * 1024
const IMAGE_TYPES = ['image/jpeg', 'image/jpg', 'image/png', 'image/gif', 'image/webp', 'image/bmp']
const IMAGE_ACCEPT = 'image/jpeg,image/png,image/gif,image/webp,image/bmp'
const VIDEO_ACCEPT = 'video/mp4,video/webm,.mp4,.webm'

const props = defineProps({
  // 是否自带「图片」「视频」按钮；发布框把按钮放在底栏里，所以关掉这里
  showActions: { type: Boolean, default: true },
  disabled: { type: Boolean, default: false }
})
// 列表项：{ token, url, type, contentType, size, width, height, existing }
const media = defineModel({ type: Array, default: () => [] })
const emit = defineEmits(['busy'])

const imageInput = ref(null)
const videoInput = ref(null)
// 正在上传的临时项：{ uid, type, name, previewUrl, progress }
const pending = ref([])
const removing = ref(0)
let seq = 0

const items = computed(() => (Array.isArray(media.value) ? media.value : []))
const imageCount = computed(() => items.value.filter((m) => Number(m.type) === IMAGE).length + pending.value.filter((p) => p.type === IMAGE).length)
const videoCount = computed(() => items.value.filter((m) => Number(m.type) === VIDEO).length + pending.value.filter((p) => p.type === VIDEO).length)
const hasImage = computed(() => imageCount.value > 0)
const hasVideo = computed(() => videoCount.value > 0)
const busy = computed(() => pending.value.length > 0 || removing.value > 0)

watch(busy, (value) => emit('busy', value))

const createPreviewUrl = (file) => {
  if (typeof URL === 'undefined' || typeof URL.createObjectURL !== 'function') return ''
  try {
    return URL.createObjectURL(file)
  } catch (e) {
    return ''
  }
}

const revokePreviewUrl = (url) => {
  if (!url || typeof URL === 'undefined' || typeof URL.revokeObjectURL !== 'function') return
  try {
    URL.revokeObjectURL(url)
  } catch (e) {
    // 忽略释放失败
  }
}

const isImageFile = (file) => {
  const type = (file?.type || '').toLowerCase()
  if (type) return IMAGE_TYPES.includes(type)
  return /\.(jpe?g|png|gif|webp|bmp)$/i.test(file?.name || '')
}

const isVideoFile = (file) => {
  const type = (file?.type || '').toLowerCase()
  if (type) return type === 'video/mp4' || type === 'video/webm'
  return /\.(mp4|webm)$/i.test(file?.name || '')
}

const removePending = (uid) => {
  const index = pending.value.findIndex((p) => p.uid === uid)
  if (index >= 0) {
    const [removed] = pending.value.splice(index, 1)
    revokePreviewUrl(removed.previewUrl)
  }
}

const startUpload = (file, type) => {
  const item = reactive({
    uid: ++seq,
    type,
    name: file.name || '',
    previewUrl: type === IMAGE ? createPreviewUrl(file) : '',
    progress: 0
  })
  pending.value.push(item)
  uploadShareMediaAPI(file, type, (percent) => {
    item.progress = percent
  }).then((res) => {
    const vo = res?.data
    if (!vo?.token) throw new Error('上传结果异常')
    removePending(item.uid)
    media.value = [...items.value, { ...vo, existing: false }]
  }).catch(() => {
    // 具体错误提示由请求拦截器统一处理，这里只把失败项去掉，不妨碍继续发布
    removePending(item.uid)
  })
}

const handleFiles = (files, type) => {
  if (props.disabled) return
  const list = Array.from(files || [])
  if (!list.length) return

  if (type === IMAGE) {
    if (hasVideo.value) {
      ElMessage.warning('图片和视频不能同时发布')
      return
    }
    const room = MAX_IMAGES - imageCount.value
    if (room <= 0) {
      ElMessage.warning(`最多上传 ${MAX_IMAGES} 张图片`)
      return
    }
    if (list.length > room) {
      ElMessage.warning(`最多上传 ${MAX_IMAGES} 张图片，已忽略多余的文件`)
    }
    for (const file of list.slice(0, room)) {
      if (!isImageFile(file)) {
        ElMessage.warning('仅支持 JPG、PNG、GIF、WebP 或 BMP 图片')
        continue
      }
      if (file.size > MAX_IMAGE_BYTES) {
        ElMessage.warning('单张图片不能超过 10MB')
        continue
      }
      startUpload(file, IMAGE)
    }
    return
  }

  if (type === VIDEO) {
    if (hasImage.value) {
      ElMessage.warning('图片和视频不能同时发布')
      return
    }
    if (videoCount.value >= MAX_VIDEOS) {
      ElMessage.warning(`每条分享最多上传 ${MAX_VIDEOS} 个视频`)
      return
    }
    const file = list[0]
    if (!isVideoFile(file)) {
      ElMessage.warning('仅支持 MP4 或 WebM 格式的视频')
      return
    }
    if (file.size > MAX_VIDEO_BYTES) {
      ElMessage.warning('视频不能超过 100MB')
      return
    }
    startUpload(file, VIDEO)
  }
}

const handlePaste = (event) => {
  const files = Array.from(event?.clipboardData?.files || [])
  const images = files.filter((f) => (f?.type || '').toLowerCase().startsWith('image/') || isImageFile(f))
  if (!images.length) return false
  event.preventDefault?.()
  handleFiles(images, IMAGE)
  return true
}

const onPickImages = (event) => {
  handleFiles(event.target.files, IMAGE)
  event.target.value = ''
}

const onPickVideos = (event) => {
  handleFiles(event.target.files, VIDEO)
  event.target.value = ''
}

const pickImages = () => {
  if (props.disabled) return
  imageInput.value?.click()
}

const pickVideos = () => {
  if (props.disabled) return
  videoInput.value?.click()
}

const remove = async (item) => {
  if (props.disabled) return
  if (!item.existing) {
    removing.value++
    try {
      await deleteShareMediaAPI(item.token)
    } catch (e) {
      // 删除失败也把本地这一项去掉；服务端未发布的媒体会在 24 小时后自动清理
    } finally {
      removing.value--
    }
  }
  media.value = items.value.filter((m) => m.token !== item.token)
}

onBeforeUnmount(() => {
  for (const item of pending.value) {
    revokePreviewUrl(item.previewUrl)
  }
})

defineExpose({ pickImages, pickVideos, handlePaste, handleFiles })
</script>

<template>
  <div class="forum-media-uploader">
    <input
      ref="imageInput"
      class="forum-media-uploader__input"
      type="file"
      :accept="IMAGE_ACCEPT"
      multiple
      hidden
      @change="onPickImages"
    />
    <input
      ref="videoInput"
      class="forum-media-uploader__input"
      type="file"
      :accept="VIDEO_ACCEPT"
      hidden
      @change="onPickVideos"
    />

    <ul v-if="items.length || pending.length" class="forum-media-uploader__list">
      <li v-for="item in items" :key="item.token" class="forum-media-uploader__item">
        <img v-if="Number(item.type) === IMAGE" :src="item.url" alt="" />
        <span v-else class="forum-media-uploader__video">
          <el-icon><VideoCamera /></el-icon>
          视频
        </span>
        <button
          class="forum-media-uploader__remove"
          type="button"
          :aria-label="Number(item.type) === VIDEO ? '移除视频' : '移除图片'"
          :disabled="disabled"
          @click="remove(item)"
        >×</button>
      </li>
      <li
        v-for="item in pending"
        :key="`pending-${item.uid}`"
        class="forum-media-uploader__item forum-media-uploader__item--pending"
      >
        <img v-if="item.type === IMAGE && item.previewUrl" :src="item.previewUrl" alt="" />
        <span v-else class="forum-media-uploader__video">
          <el-icon>
            <VideoCamera v-if="item.type === VIDEO" />
            <Picture v-else />
          </el-icon>
          {{ item.type === VIDEO ? (item.name || '视频') : '图片' }}
        </span>
        <span
          class="forum-media-uploader__progress"
          role="progressbar"
          aria-valuemin="0"
          aria-valuemax="100"
          :aria-valuenow="item.progress"
        >{{ item.progress }}%</span>
      </li>
    </ul>

    <div v-if="showActions" class="forum-media-uploader__actions">
      <button
        class="forum-btn forum-btn--ghost"
        type="button"
        :disabled="disabled || hasVideo || imageCount >= MAX_IMAGES"
        @click="pickImages"
      >
        <el-icon><Picture /></el-icon>图片
      </button>
      <button
        class="forum-btn forum-btn--ghost"
        type="button"
        :disabled="disabled || hasImage || videoCount >= MAX_VIDEOS"
        @click="pickVideos"
      >
        <el-icon><VideoCamera /></el-icon>视频
      </button>
    </div>
  </div>
</template>
