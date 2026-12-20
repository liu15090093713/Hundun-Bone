import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessage, ElMessageBox } from 'element-plus'
import LeftSide from '@/views/user/component/Info/LeftSide.vue'
import { resetAvatarAPI, uploadAvatarAPI } from '@/api/user.js'

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('element-plus', () => ({
  ElMessage: { success: vi.fn(), warning: vi.fn() },
  ElMessageBox: { confirm: vi.fn() }
}))
vi.mock('@/api/user.js', () => ({ uploadAvatarAPI: vi.fn(), resetAvatarAPI: vi.fn() }))
vi.mock('@/assets/img/common/user.jpg', () => ({ default: '/default.jpg' }))

const store = {
  userInfo: { id: 7, username: 'alice', avatarUrl: null },
  setUserInfo: vi.fn((info) => { store.userInfo = info })
}
vi.mock('@/stores/user.js', () => ({ useUserStore: () => store }))

const stubs = { ElIcon: true, 'el-icon': true, ElDivider: true, 'el-divider': true }
const mountLeft = () => mount(LeftSide, { global: { stubs } })
const image = (name = 'me.jpg', type = 'image/jpeg', size = 1024) => {
  const file = new File([new Uint8Array(1)], name, { type })
  Object.defineProperty(file, 'size', { value: size })
  return file
}
const choose = async (wrapper, file) => {
  const input = wrapper.find('input[type="file"]')
  Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
  await input.trigger('change')
  await flushPromises()
}

beforeEach(() => {
  vi.clearAllMocks()
  store.userInfo = { id: 7, username: 'alice', avatarUrl: null }
  uploadAvatarAPI.mockResolvedValue({ data: { avatarUrl: '/api/avatar/0123456789abcdef0123456789abcdef' } })
  resetAvatarAPI.mockResolvedValue({})
})

describe('个人信息页的头像设置', () => {
  it('没有上传过头像时显示默认头像，也不显示"恢复默认"', () => {
    const wrapper = mountLeft()

    expect(wrapper.find('.img-box img').attributes('src')).toBe('/default.jpg')
    expect(wrapper.find('.avatar-reset').exists()).toBe(false)
  })

  it('点头像会打开选择文件的窗口', async () => {
    const wrapper = mountLeft()
    const input = wrapper.find('input[type="file"]')
    const click = vi.spyOn(input.element, 'click')

    await wrapper.find('.img-box').trigger('click')

    expect(click).toHaveBeenCalled()
  })

  it('选好图片后上传，并把新地址写进用户资料（顶栏随之更新）', async () => {
    const wrapper = mountLeft()

    await choose(wrapper, image())

    expect(uploadAvatarAPI).toHaveBeenCalledTimes(1)
    expect(store.setUserInfo).toHaveBeenCalledWith(expect.objectContaining({
      avatarUrl: '/api/avatar/0123456789abcdef0123456789abcdef'
    }))
    expect(ElMessage.success).toHaveBeenCalledWith('头像已更新')
  })

  it('非图片或超过 5MB 的文件不会上传', async () => {
    const wrapper = mountLeft()

    await choose(wrapper, image('a.txt', 'text/plain'))
    await choose(wrapper, image('big.jpg', 'image/jpeg', 6 * 1024 * 1024))

    expect(uploadAvatarAPI).not.toHaveBeenCalled()
    expect(ElMessage.warning).toHaveBeenCalledTimes(2)
  })

  it('上传失败时保留原来的头像', async () => {
    uploadAvatarAPI.mockRejectedValueOnce(new Error('network'))
    const wrapper = mountLeft()

    await choose(wrapper, image())

    expect(store.setUserInfo).not.toHaveBeenCalled()
    expect(wrapper.find('.img-box img').attributes('src')).toBe('/default.jpg')
  })

  it('上传过头像后出现"恢复默认"，确认后清空头像', async () => {
    store.userInfo = { id: 7, username: 'alice', avatarUrl: '/api/avatar/0123456789abcdef0123456789abcdef' }
    ElMessageBox.confirm.mockResolvedValue('confirm')
    const wrapper = mountLeft()

    expect(wrapper.find('.img-box img').attributes('src')).toBe('/api/avatar/0123456789abcdef0123456789abcdef')
    await wrapper.find('.avatar-reset').trigger('click')
    await flushPromises()

    expect(resetAvatarAPI).toHaveBeenCalled()
    expect(store.setUserInfo).toHaveBeenCalledWith(expect.objectContaining({ avatarUrl: null }))
    expect(ElMessage.success).toHaveBeenCalledWith('已恢复默认头像')
  })

  it('取消确认时不会删除头像', async () => {
    store.userInfo = { id: 7, username: 'alice', avatarUrl: '/api/avatar/0123456789abcdef0123456789abcdef' }
    ElMessageBox.confirm.mockRejectedValueOnce(new Error('cancel'))
    const wrapper = mountLeft()

    await wrapper.find('.avatar-reset').trigger('click')
    await flushPromises()

    expect(resetAvatarAPI).not.toHaveBeenCalled()
    expect(store.setUserInfo).not.toHaveBeenCalled()
  })
})
