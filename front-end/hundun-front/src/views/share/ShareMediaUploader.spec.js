import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessage } from 'element-plus'
import ShareMediaUploader from '@/views/share/ShareMediaUploader.vue'
import { deleteShareMediaAPI, uploadShareMediaAPI } from '@/api/share.js'

vi.mock('element-plus', () => ({ ElMessage: { warning: vi.fn(), error: vi.fn() } }))
vi.mock('@/api/share.js', () => ({
  uploadShareMediaAPI: vi.fn(),
  deleteShareMediaAPI: vi.fn()
}))

const stubs = { ElIcon: true, 'el-icon': true }
const imageFile = (name = 'shot.png') => new File(['x'], name, { type: 'image/png' })
const videoFile = (name = 'clip.mp4') => new File(['x'], name, { type: 'video/mp4' })

const mountUploader = async (props = {}) => {
  const wrapper = mount(ShareMediaUploader, { props, global: { stubs } })
  await flushPromises()
  return wrapper
}

const pickFiles = async (wrapper, inputIndex, files) => {
  const input = wrapper.findAll('input[type="file"]')[inputIndex]
  Object.defineProperty(input.element, 'files', { value: files, configurable: true })
  await input.trigger('change')
  await flushPromises()
}

const setSize = (file, size) => {
  Object.defineProperty(file, 'size', { value: size, configurable: true })
  return file
}

const existingImage = (token, extra = {}) => ({
  token, url: `/api/media/${token}`, type: 1, existing: true, ...extra
})

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ShareMediaUploader', () => {
  it('选中图片后立即上传，显示进度，完成后加入列表并通知忙碌状态变化', async () => {
    let resolveUpload
    let progressCallback
    uploadShareMediaAPI.mockImplementation((file, type, onProgress) => {
      progressCallback = onProgress
      return new Promise((resolve) => { resolveUpload = resolve })
    })
    const wrapper = await mountUploader()
    const file = imageFile()

    await pickFiles(wrapper, 0, [file])
    expect(uploadShareMediaAPI).toHaveBeenCalledWith(file, 1, expect.any(Function))
    expect(wrapper.emitted('busy').pop()[0]).toBe(true)

    progressCallback(40)
    await flushPromises()
    expect(wrapper.find('[role="progressbar"]').text()).toBe('40%')

    const vo = { token: 't1', url: '/api/media/t1', type: 1, contentType: 'image/png' }
    resolveUpload({ data: vo })
    await flushPromises()

    expect(wrapper.find('[role="progressbar"]').exists()).toBe(false)
    expect(wrapper.find('.forum-media-uploader__item img').attributes('src')).toBe('/api/media/t1')
    expect(wrapper.emitted('update:modelValue').pop()[0]).toEqual([{ ...vo, existing: false }])
    expect(wrapper.emitted('busy').pop()[0]).toBe(false)
  })

  it('上传失败时去掉临时项，不影响继续使用', async () => {
    uploadShareMediaAPI.mockRejectedValue(new Error('too large'))
    const wrapper = await mountUploader()

    await pickFiles(wrapper, 0, [imageFile()])

    expect(wrapper.find('.forum-media-uploader__item').exists()).toBe(false)
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
    expect(wrapper.emitted('busy').pop()[0]).toBe(false)
  })

  it('移除刚上传、还没发布的图片会立即调用删除接口', async () => {
    deleteShareMediaAPI.mockResolvedValue({ data: null })
    const wrapper = await mountUploader({
      modelValue: [{ token: 't1', url: '/api/media/t1', type: 1, existing: false }]
    })

    await wrapper.find('.forum-media-uploader__remove').trigger('click')
    await flushPromises()

    expect(deleteShareMediaAPI).toHaveBeenCalledWith('t1')
    expect(wrapper.emitted('update:modelValue').pop()[0]).toEqual([])
  })

  it('移除已发布过的媒体不调用删除接口，保存时由后端同步删除', async () => {
    const wrapper = await mountUploader({ modelValue: [existingImage('old1')] })

    await wrapper.find('.forum-media-uploader__remove').trigger('click')
    await flushPromises()

    expect(deleteShareMediaAPI).not.toHaveBeenCalled()
    expect(wrapper.emitted('update:modelValue').pop()[0]).toEqual([])
  })

  it('图片和视频不能同时发布', async () => {
    const wrapper = await mountUploader({ modelValue: [existingImage('a')] })

    await pickFiles(wrapper, 1, [videoFile()])

    expect(ElMessage.warning).toHaveBeenCalledWith('图片和视频不能同时发布')
    expect(uploadShareMediaAPI).not.toHaveBeenCalled()

    await wrapper.setProps({ modelValue: [{ token: 'v', url: '/api/media/v', type: 2, existing: false }] })
    await pickFiles(wrapper, 0, [imageFile()])
    expect(ElMessage.warning).toHaveBeenCalledWith('图片和视频不能同时发布')
    expect(uploadShareMediaAPI).not.toHaveBeenCalled()
  })

  it('每条分享最多 9 张图片', async () => {
    const nine = Array.from({ length: 9 }, (_, i) => existingImage(`t${i}`))
    const wrapper = await mountUploader({ modelValue: nine })

    await pickFiles(wrapper, 0, [imageFile()])

    expect(ElMessage.warning).toHaveBeenCalledWith('最多上传 9 张图片')
    expect(uploadShareMediaAPI).not.toHaveBeenCalled()
  })

  it('选多了图片时只上传剩余名额', async () => {
    uploadShareMediaAPI.mockResolvedValue({ data: { token: 'new', url: '/api/media/new', type: 1 } })
    const eight = Array.from({ length: 8 }, (_, i) => existingImage(`t${i}`))
    const wrapper = await mountUploader({ modelValue: eight })

    await pickFiles(wrapper, 0, [imageFile('1.png'), imageFile('2.png'), imageFile('3.png')])

    expect(ElMessage.warning).toHaveBeenCalledWith('最多上传 9 张图片，已忽略多余的文件')
    expect(uploadShareMediaAPI).toHaveBeenCalledTimes(1)
  })

  it('不支持的类型或超过 10MB 的图片不会上传', async () => {
    const wrapper = await mountUploader()

    await pickFiles(wrapper, 0, [new File(['x'], 'note.txt', { type: 'text/plain' })])
    expect(ElMessage.warning).toHaveBeenCalledWith('仅支持 JPG、PNG、GIF、WebP 或 BMP 图片')

    await pickFiles(wrapper, 0, [setSize(imageFile('big.png'), 10 * 1024 * 1024 + 1)])
    expect(ElMessage.warning).toHaveBeenCalledWith('单张图片不能超过 10MB')
    expect(uploadShareMediaAPI).not.toHaveBeenCalled()
  })

  it('选择视频后以 type=2 上传', async () => {
    uploadShareMediaAPI.mockResolvedValue({ data: { token: 'v1', url: '/api/media/v1', type: 2 } })
    const wrapper = await mountUploader()
    const file = videoFile()

    await pickFiles(wrapper, 1, [file])

    expect(uploadShareMediaAPI).toHaveBeenCalledWith(file, 2, expect.any(Function))
    expect(wrapper.find('.forum-media-uploader__video').text()).toContain('视频')
    expect(wrapper.emitted('update:modelValue').pop()[0][0]).toMatchObject({ token: 'v1', type: 2, existing: false })
  })

  it('粘贴截图会阻止默认粘贴并上传图片，粘贴普通文本不受影响', async () => {
    uploadShareMediaAPI.mockResolvedValue({ data: { token: 'p1', url: '/api/media/p1', type: 1 } })
    const wrapper = await mountUploader()
    const file = imageFile('paste.png')
    const imagePaste = { clipboardData: { files: [file] }, preventDefault: vi.fn() }

    expect(wrapper.vm.handlePaste(imagePaste)).toBe(true)
    await flushPromises()
    expect(imagePaste.preventDefault).toHaveBeenCalled()
    expect(uploadShareMediaAPI).toHaveBeenCalledWith(file, 1, expect.any(Function))

    uploadShareMediaAPI.mockClear()
    const textPaste = { clipboardData: { files: [] }, preventDefault: vi.fn() }
    expect(wrapper.vm.handlePaste(textPaste)).toBe(false)
    expect(textPaste.preventDefault).not.toHaveBeenCalled()
    expect(uploadShareMediaAPI).not.toHaveBeenCalled()
  })
})
