import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessage } from 'element-plus'
import ShareComposer from '@/views/share/ShareComposer.vue'
import { publishShareAPI } from '@/api/share.js'

vi.mock('element-plus', () => ({ ElMessage: { success: vi.fn() } }))
vi.mock('@/api/share.js', () => ({ publishShareAPI: vi.fn() }))

const stubs = { ElIcon: true, 'el-icon': true }
const mountComposer = async () => {
  const wrapper = mount(ShareComposer, { global: { stubs } })
  await flushPromises()
  return wrapper
}
const type = async (wrapper, value) => {
  await wrapper.find('textarea').setValue(value)
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ShareComposer', () => {
  it('输入框有可见的文字标签，不是只靠占位文字', async () => {
    const wrapper = await mountComposer()
    expect(wrapper.find('label').text()).toBe('今天看到什么有意思的？')
    expect(wrapper.find('textarea').attributes('id')).toBe(wrapper.find('label').attributes('for'))
  })

  it('内容为空时"发布"不可用，写了内容才能点', async () => {
    const wrapper = await mountComposer()
    expect(wrapper.find('button[type="submit"]').element.disabled).toBe(true)

    await type(wrapper, '   ')
    expect(wrapper.find('button[type="submit"]').element.disabled).toBe(true)

    await type(wrapper, '看到一个好项目')
    expect(wrapper.find('button[type="submit"]').element.disabled).toBe(false)
  })

  it('发布纯文字：去掉首尾空格后提交，成功后清空输入框并通知父组件', async () => {
    const created = { id: 5, type: 2, content: '看到一个好项目' }
    publishShareAPI.mockResolvedValue({ data: created })
    const wrapper = await mountComposer()

    await type(wrapper, '  看到一个好项目  ')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(publishShareAPI).toHaveBeenCalledWith({ type: 2, content: '看到一个好项目' })
    expect(wrapper.find('textarea').element.value).toBe('')
    expect(wrapper.emitted('published')[0][0]).toEqual(created)
    expect(ElMessage.success).toHaveBeenCalled()
  })

  it('发布失败（例如新账号还在冷静期）时保留已输入的内容，方便重试', async () => {
    publishShareAPI.mockRejectedValue(new Error('cooldown'))
    const wrapper = await mountComposer()

    await type(wrapper, '第一次分享')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('textarea').element.value).toBe('第一次分享')
    expect(wrapper.emitted('published')).toBeUndefined()
    expect(wrapper.find('button[type="submit"]').element.disabled).toBe(false)
  })

  it('Ctrl + 回车发布，单独按回车只是换行', async () => {
    publishShareAPI.mockResolvedValue({ data: { id: 6 } })
    const wrapper = await mountComposer()
    await type(wrapper, '两行\n文字')

    await wrapper.find('textarea').trigger('keydown', { key: 'Enter' })
    expect(publishShareAPI).not.toHaveBeenCalled()

    await wrapper.find('textarea').trigger('keydown', { key: 'Enter', ctrlKey: true })
    await flushPromises()
    expect(publishShareAPI).toHaveBeenCalledTimes(1)
    expect(publishShareAPI.mock.calls[0][0].content).toBe('两行\n文字')
  })

  it('点"分享链接"只是通知父组件打开弹窗，不会自己发布', async () => {
    const wrapper = await mountComposer()
    await wrapper.findAll('button').find((b) => b.text().includes('分享链接')).trigger('click')

    expect(wrapper.emitted('compose-link')).toHaveLength(1)
    expect(publishShareAPI).not.toHaveBeenCalled()
  })

  it('内容有长度上限，不会提交超长文字', async () => {
    const wrapper = await mountComposer()
    expect(Number(wrapper.find('textarea').attributes('maxlength'))).toBe(2000)
  })
})
