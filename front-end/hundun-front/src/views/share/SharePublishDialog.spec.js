import { defineComponent } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessage } from 'element-plus'
import SharePublishDialog from '@/views/share/SharePublishDialog.vue'
import {
  previewUrlAPI, publishShareAPI, updateShareAPI, uploadShareMediaAPI, deleteShareMediaAPI
} from '@/api/share.js'

vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), warning: vi.fn(), error: vi.fn() }
}))
vi.mock('@/api/share.js', () => ({
  previewUrlAPI: vi.fn(),
  publishShareAPI: vi.fn(),
  updateShareAPI: vi.fn(),
  uploadShareMediaAPI: vi.fn(),
  deleteShareMediaAPI: vi.fn()
}))

const DialogStub = defineComponent({
  props: ['modelValue', 'title'],
  emits: ['update:modelValue'],
  template: '<div class="el-dialog"><h2>{{ title }}</h2><slot /><slot name="footer" /></div>'
})
const FormStub = defineComponent({
  props: ['model', 'rules', 'labelPosition'],
  methods: {
    validate: () => Promise.resolve(true),
    clearValidate: () => {}
  },
  template: '<form class="el-form"><slot /></form>'
})
const FormItemStub = defineComponent({
  props: ['label', 'prop'],
  template: '<div class="el-form-item"><span class="el-form-item__label">{{ label }}</span><slot /></div>'
})
const InputStub = defineComponent({
  props: {
    modelValue: { type: [String, Number], default: '' },
    type: { type: String, default: 'text' }
  },
  emits: ['update:modelValue', 'input'],
  methods: {
    onInput(event) {
      this.$emit('update:modelValue', event.target.value)
      this.$emit('input', event)
    }
  },
  template: `
    <textarea v-if="type === 'textarea'" :value="modelValue" @input="onInput"></textarea>
    <input v-else :value="modelValue" @input="onInput" />
  `
})
const ButtonStub = defineComponent({
  props: { disabled: Boolean },
  template: '<button type="button" :disabled="disabled"><slot /></button>'
})

const stubs = {
  'el-dialog': DialogStub, ElDialog: DialogStub,
  'el-form': FormStub, ElForm: FormStub,
  'el-form-item': FormItemStub, ElFormItem: FormItemStub,
  'el-input': InputStub, ElInput: InputStub,
  'el-button': ButtonStub, ElButton: ButtonStub,
  'el-icon': true, ElIcon: true
}

const mountDialog = async (props = {}) => {
  const wrapper = mount(SharePublishDialog, {
    props: { modelValue: false, share: null, ...props },
    global: { stubs }
  })
  await wrapper.setProps({ modelValue: true })
  await flushPromises()
  return wrapper
}

const findButton = (wrapper, text) => wrapper.findAll('button').find((b) => b.text() === text)

const pickImage = async (wrapper, file) => {
  const input = wrapper.findAll('input[type="file"]')[0]
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
  await flushPromises()
}

beforeEach(() => {
  vi.clearAllMocks()
  previewUrlAPI.mockResolvedValue({ data: {} })
})

describe('SharePublishDialog', () => {
  it('编辑分享时回填已有媒体；移除已有媒体不立即删除，保存时提交剩余的 token', async () => {
    const share = {
      id: 7, type: 2, content: '旧内容',
      media: [
        { token: 'old1', url: '/api/media/old1', type: 1 },
        { token: 'old2', url: '/api/media/old2', type: 1 }
      ]
    }
    updateShareAPI.mockResolvedValue({ data: { id: 7 } })
    const wrapper = await mountDialog({ share })
    expect(wrapper.findAll('.forum-media-uploader__item')).toHaveLength(2)

    await wrapper.findAll('.forum-media-uploader__remove')[0].trigger('click')
    await flushPromises()
    expect(deleteShareMediaAPI).not.toHaveBeenCalled()

    await findButton(wrapper, '保存').trigger('click')
    await flushPromises()

    expect(updateShareAPI).toHaveBeenCalledWith(7, {
      type: 2, url: null, title: null, summary: null, content: '旧内容', mediaTokens: ['old2']
    })
    expect(wrapper.emitted('saved')[0][0]).toEqual({ id: 7 })
  })

  it('编辑带媒体的纯文字分享，正文清空后仍可用剩余媒体保存', async () => {
    const share = {
      id: 11, type: 2, content: '旧文字',
      media: [{ token: 'm1', url: '/api/media/m1', type: 1 }]
    }
    updateShareAPI.mockResolvedValue({ data: share })
    const wrapper = await mountDialog({ share })

    const content = wrapper.findAll('textarea')[0]
    await content.setValue('')
    await findButton(wrapper, '保存').trigger('click')
    await flushPromises()

    expect(updateShareAPI).toHaveBeenCalledWith(11, {
      type: 2, url: null, title: null, summary: null, content: '', mediaTokens: ['m1']
    })
  })

  it('把已有媒体全部移除后保存，提交空数组让后端删除文件', async () => {
    const share = {
      id: 12, type: 2, content: '文字还在',
      media: [{ token: 'only', url: '/api/media/only', type: 1 }]
    }
    updateShareAPI.mockResolvedValue({ data: share })
    const wrapper = await mountDialog({ share })

    await wrapper.find('.forum-media-uploader__remove').trigger('click')
    await flushPromises()
    await findButton(wrapper, '保存').trigger('click')
    await flushPromises()

    expect(updateShareAPI).toHaveBeenCalledWith(12, {
      type: 2, url: null, title: null, summary: null, content: '文字还在', mediaTokens: []
    })
  })

  it('新发布链接分享时带上刚上传的图片 token', async () => {
    uploadShareMediaAPI.mockResolvedValue({ data: { token: 'new1', url: '/api/media/new1', type: 1 } })
    publishShareAPI.mockResolvedValue({ data: { id: 8 } })
    const wrapper = await mountDialog()

    const urlInput = wrapper.findAll('input').find((i) => i.attributes('type') !== 'file')
    await urlInput.setValue('https://example.com')
    const content = wrapper.findAll('textarea')[1]
    await content.setValue('推荐语')
    await pickImage(wrapper, new File(['x'], 'shot.png', { type: 'image/png' }))

    await findButton(wrapper, '发布').trigger('click')
    await flushPromises()

    expect(publishShareAPI).toHaveBeenCalledWith({
      type: 1, url: 'https://example.com', title: '', summary: '', content: '推荐语', mediaTokens: ['new1']
    })
  })

  it('媒体还在上传时点保存会提示并等待，不提交', async () => {
    uploadShareMediaAPI.mockImplementation(() => new Promise(() => {}))
    const share = { id: 13, type: 2, content: '文字', media: [] }
    const wrapper = await mountDialog({ share })

    await pickImage(wrapper, new File(['x'], 'slow.png', { type: 'image/png' }))
    await findButton(wrapper, '保存').trigger('click')
    await flushPromises()

    expect(ElMessage.warning).toHaveBeenCalledWith('图片或视频还在上传，请稍候')
    expect(updateShareAPI).not.toHaveBeenCalled()
  })
})
