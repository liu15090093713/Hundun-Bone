<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Link, Loading, Promotion } from '@element-plus/icons-vue'
import { previewUrlAPI, publishShareAPI, updateShareAPI } from '@/api/share.js'

/**
 * 发布 / 编辑分享的对话框。
 * modelValue 控制显隐；share 传入已有分享时为编辑模式（类型不可改）。
 */
const props = defineProps({
  modelValue: { type: Boolean, default: false },
  share: { type: Object, default: null }
})
const emit = defineEmits(['update:modelValue', 'saved'])

const LINK = 1
const TEXT = 2
const LINK_COMMENT_MAX = 500
const TEXT_MAX = 2000

const isEdit = computed(() => !!props.share)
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

const form = reactive({
  type: LINK,
  url: '',
  title: '',
  summary: '',
  content: ''
})

const contentMax = computed(() => (form.type === LINK ? LINK_COMMENT_MAX : TEXT_MAX))
const contentLabel = computed(() => (form.type === LINK ? '推荐语' : '内容'))

const rules = computed(() => ({
  url: form.type === LINK
    ? [
        { required: true, message: '请输入链接', trigger: 'blur' },
        { pattern: /^https?:\/\/\S+$/i, message: '仅支持 http 或 https 链接', trigger: 'blur' },
        { max: 2048, message: '链接过长', trigger: 'blur' }
      ]
    : [],
  content: [
    { required: true, message: form.type === LINK ? '写一两句推荐语吧' : '请输入内容', trigger: 'blur' },
    { max: contentMax.value, message: `${contentLabel.value}最多 ${contentMax.value} 字`, trigger: 'blur' }
  ]
}))

const resetForm = () => {
  form.type = props.share ? props.share.type : LINK
  form.url = props.share?.url || ''
  form.title = props.share?.title || ''
  form.summary = props.share?.summary || ''
  form.content = props.share?.content || ''
  existingHint.value = ''
  fetchFailed.value = false
}

watch(() => props.modelValue, (open) => {
  if (open) {
    resetForm()
    formRef.value?.clearValidate()
  }
})

const isHttpUrl = (value) => /^https?:\/\/\S+$/i.test(value || '')

// 粘贴链接后自动抓取标题和简介；抓不到就提示手填
let previewTimer = null
const schedulePreview = () => {
  if (previewTimer) clearTimeout(previewTimer)
  previewTimer = setTimeout(fetchPreview, 600)
}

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
      ? `${data.existingUsername} 之前分享过这个链接，可以继续分享并写下你的看法`
      : ''
    fetchFailed.value = !data.title
  } catch (e) {
    // 链接不合法或服务不可用时由拦截器提示，用户仍可手动填写标题
    fetchFailed.value = true
  } finally {
    previewLoading.value = false
  }
}

const buildDto = () => ({
  type: form.type,
  url: form.type === LINK ? form.url.trim() : null,
  title: form.type === LINK ? form.title.trim() : null,
  summary: form.type === LINK ? form.summary.trim() : null,
  content: form.content.trim()
})

const submit = async () => {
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
    ElMessage.success(props.share ? '已保存修改' : '分享成功')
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
    :title="isEdit ? '编辑分享' : '分享一点有意思的东西'"
    width="560px"
    class="publish-dialog"
    :close-on-click-modal="false"
    :close-on-press-escape="!submitting"
    append-to-body
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item v-if="!isEdit" label="分享类型">
        <el-radio-group v-model="form.type">
          <el-radio-button :value="LINK">链接</el-radio-button>
          <el-radio-button :value="TEXT">纯文字</el-radio-button>
        </el-radio-group>
      </el-form-item>

      <template v-if="form.type === LINK">
        <el-form-item label="链接" prop="url">
          <el-input
            v-model.trim="form.url"
            placeholder="https:// 粘贴链接后自动获取标题"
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
        <p v-else-if="fetchFailed && isHttpUrl(form.url)" class="tip warn">
          没能自动获取标题，请手动填写
        </p>
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="300" show-word-limit placeholder="网页标题（可修改）" />
        </el-form-item>
        <el-form-item label="简介" prop="summary">
          <el-input
            v-model="form.summary"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="网页简介（可修改）"
          />
        </el-form-item>
      </template>

      <el-form-item :label="contentLabel" prop="content">
        <el-input
          v-model="form.content"
          type="textarea"
          :rows="form.type === LINK ? 3 : 6"
          :maxlength="contentMax"
          show-word-limit
          :placeholder="form.type === LINK ? '为什么觉得有意思？一两句就好' : '写下想分享的内容'"
        />
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button :disabled="submitting" @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">
        <el-icon v-if="!submitting" style="margin-right: 4px;"><Promotion /></el-icon>
        {{ isEdit ? '保存' : '发布' }}
      </el-button>
    </template>
  </el-dialog>
</template>

<style lang="less">
.publish-dialog {
  .el-dialog {
    border-radius: 18px;
  }
  .el-radio-button__original-radio:checked + .el-radio-button__inner {
    background-color: #C3272B;
    border-color: #C3272B;
    box-shadow: -1px 0 0 0 #C3272B;
  }
  .el-button--primary {
    background-color: #C3272B;
    border-color: #C3272B;
    &:hover,
    &:focus {
      background-color: #D64A4F;
      border-color: #D64A4F;
    }
  }
  .tip {
    margin: -8px 0 14px;
    font-size: 12px;
    color: #888;
    &.warn {
      color: #C3272B;
    }
  }
  @media (max-width: 600px) {
    width: 92% !important;
  }
}
</style>
