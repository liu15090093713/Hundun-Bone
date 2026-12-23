<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Link, Loading } from '@element-plus/icons-vue'
import { previewUrlAPI, publishShareAPI, updateShareAPI } from '@/api/share.js'
import ShareMediaUploader from '@/views/share/ShareMediaUploader.vue'

/**
 * 分享链接 / 编辑分享的对话框。
 * modelValue 控制显隐；share 传入已有分享时为编辑模式，否则是发布一条链接分享。
 * （纯文字的发布在页面顶部的输入框里完成，不经过这里。）
 */
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  share: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'saved'])

const LINK = 1
const LINK_COMMENT_MAX = 500
const TEXT_MAX = 2000

const isEdit = computed(() => !!props.share)
const isLink = computed(() => form.type === LINK)
const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

const formRef = ref(null)
const submitting = ref(false)
const previewLoading = ref(false)
// 之前有人分享过同一链接时的提示
const existingHint = ref('')
// 自动抓取失败时提醒用户手动填写
const fetchFailed = ref(false)

// 当前保留的媒体；已有分享里的媒体带 existing=true，移除时不立即删文件，保存时由后端同步
const media = ref([])
const uploaderBusy = ref(false)

const form = reactive({
  type: LINK,
  url: '',
  title: '',
  summary: '',
  content: ''
})

const contentMax = computed(() => (isLink.value ? LINK_COMMENT_MAX : TEXT_MAX))
const contentLabel = computed(() => (isLink.value ? '你的推荐语' : '内容'))

const rules = computed(() => ({
  url: isLink.value
    ? [
        { required: true, message: '请输入网址', trigger: 'blur' },
        { pattern: /^https?:\/\/\S+$/i, message: '仅支持 http 或 https 开头的网址', trigger: 'blur' },
        { max: 2048, message: '网址过长', trigger: 'blur' }
      ]
    : [],
  content: [
    {
      // 链接分享仍然要写推荐语；纯文字分享带上图片或视频时正文可以为空
      required: isLink.value || media.value.length === 0,
      message: isLink.value ? '写一两句推荐语吧' : '请输入内容',
      trigger: 'blur'
    },
    { max: contentMax.value, message: `${contentLabel.value}最多 ${contentMax.value} 字`, trigger: 'blur' }
  ]
}))

const resetForm = () => {
  form.type = props.share ? props.share.type : LINK
  form.url = props.share?.url || ''
  form.title = props.share?.title || ''
  form.summary = props.share?.summary || ''
  form.content = props.share?.content || ''
  const existingMedia = Array.isArray(props.share?.media) ? props.share.media : []
  media.value = existingMedia.map((m) => ({ ...m, existing: !!props.share }))
  existingHint.value = ''
  fetchFailed.value = false
  uploaderBusy.value = false
}

watch(() => props.modelValue, (open) => {
  if (open) {
    resetForm()
    formRef.value?.clearValidate()
  }
})

const isHttpUrl = (value) => /^https?:\/\/\S+$/i.test(value || '')

// 粘贴网址后自动抓取标题和简介；抓不到就提示手填
let previewTimer = null
const schedulePreview = () => {
  if (previewTimer) clearTimeout(previewTimer)
  previewTimer = setTimeout(fetchPreview, 600)
}

onBeforeUnmount(() => {
  if (previewTimer) clearTimeout(previewTimer)
})

const fetchPreview = async () => {
  const url = form.url.trim()
  if (!isHttpUrl(url)) return
  previewLoading.value = true
  try {
    const res = await previewUrlAPI(url)
    const data = res.data || {}
    if (!form.title && data.title) form.title = data.title
    if (!form.summary && data.summary) form.summary = data.summary
    existingHint.value = data.existingUsername
      ? `${data.existingUsername} 之前分享过这个网址，你仍然可以分享并写下自己的看法。`
      : ''
    fetchFailed.value = !data.title
  } catch (e) {
    // 网址不合法或服务不可用时由拦截器提示，用户仍可手动填写标题
    fetchFailed.value = true
  } finally {
    previewLoading.value = false
  }
}

const buildDto = () => ({
  type: form.type,
  url: isLink.value ? form.url.trim() : null,
  title: isLink.value ? form.title.trim() : null,
  summary: isLink.value ? form.summary.trim() : null,
  content: form.content.trim(),
  // 编辑时也总是传最终列表：空数组表示把媒体全部移除，后端据此删除文件；
  // 不传才会被后端当成"不改动媒体"
  mediaTokens: media.value.map((m) => m.token)
})

const submit = async () => {
  if (uploaderBusy.value) {
    ElMessage.warning('图片或视频还在上传，请稍候')
    return
  }
  let valid = false
  try {
    valid = await formRef.value.validate()
  } catch (e) {
    valid = false
  }
  if (!valid) return
  submitting.value = true
  try {
    const dto = buildDto()
    const res = props.share
      ? await updateShareAPI(props.share.id, dto)
      : await publishShareAPI(dto)
    ElMessage.success(props.share ? '已保存修改' : '已发布')
    emit('saved', res.data)
    visible.value = false
  } catch (e) {
    // 错误提示（含新用户冷静期）由请求拦截器统一处理，保留已填内容供用户重试
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog
    v-model="visible"
    :title="isEdit ? (isLink ? '编辑链接分享' : '编辑分享') : '分享一个链接'"
    width="580px"
    class="forum-dialog"
    :close-on-click-modal="false"
    :close-on-press-escape="!submitting"
    append-to-body
  >
    <p v-if="!isEdit" class="lead">粘贴网址后会自动获取标题和简介，你可以修改它们。</p>

    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <template v-if="isLink">
        <el-form-item label="网址" prop="url">
          <el-input
            v-model.trim="form.url"
            placeholder="https://"
            inputmode="url"
            autocomplete="off"
            clearable
            @input="schedulePreview"
          >
            <template #suffix>
              <el-icon v-if="previewLoading" class="is-loading"><Loading /></el-icon>
              <el-icon v-else><Link /></el-icon>
            </template>
          </el-input>
        </el-form-item>
        <p v-if="existingHint" class="tip">{{ existingHint }}</p>
        <p v-else-if="fetchFailed && isHttpUrl(form.url)" class="tip tip--warn">
          没能自动获取标题，请手动填写
        </p>
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="300" show-word-limit placeholder="网页标题" />
        </el-form-item>
        <el-form-item label="简介" prop="summary">
          <el-input
            v-model="form.summary"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="网页简介"
          />
        </el-form-item>
      </template>

      <el-form-item :label="contentLabel" prop="content">
        <el-input
          v-model="form.content"
          type="textarea"
          :rows="isLink ? 3 : 6"
          :maxlength="contentMax"
          show-word-limit
          :placeholder="isLink ? '为什么觉得有意思？一两句就好' : '写下想分享的内容'"
        />
      </el-form-item>

      <el-form-item label="图片 / 视频">
        <ShareMediaUploader
          v-model="media"
          :disabled="submitting"
          @busy="uploaderBusy = $event"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button :disabled="submitting" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">
        {{ isEdit ? '保存' : '发布' }}
      </el-button>
    </template>
  </el-dialog>
</template>
