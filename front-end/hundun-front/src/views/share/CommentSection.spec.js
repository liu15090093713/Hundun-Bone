import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessageBox } from 'element-plus'
import CommentSection from '@/views/share/CommentSection.vue'
import { deleteCommentAPI, getCommentsAPI, publishCommentAPI, updateCommentAPI } from '@/api/share.js'

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('element-plus', () => ({ ElMessage: { success: vi.fn() }, ElMessageBox: { confirm: vi.fn() } }))
vi.mock('@/api/share.js', () => ({
  getCommentsAPI: vi.fn(), publishCommentAPI: vi.fn(), updateCommentAPI: vi.fn(), deleteCommentAPI: vi.fn()
}))

const store = { userInfo: { id: 7, status: 1 } }
vi.mock('@/stores/user.js', () => ({ useUserStore: () => store }))

const author = (id) => ({ id, username: 'user' + id, nickname: '用户' + id })
const comment = (id, parentId, userId, extra = {}) => ({
  id, shareId: 100, userId, parentId, content: `评论 ${id}`, createdAt: '2026-12-09 10:00:00',
  edited: false, deleted: false, replyToName: null, author: author(userId), replies: [], total: 0, ...extra
})
const tree = [
  comment(1, null, 2, { replies: [comment(2, 1, 3, { replyToName: '用户2' })] }),
  comment(3, null, 7)
]
const page = (total) => tree.map((c) => ({ ...c, total, replies: c.replies.map((r) => ({ ...r, total })) }))

const mountSection = async (open = true) => {
  const wrapper = mount(CommentSection, { props: { shareId: 100, open }, global: { stubs: { ElIcon: true, 'el-icon': true } } })
  await flushPromises()
  return wrapper
}
const type = async (wrapper, value) => {
  await wrapper.find('textarea').setValue(value)
}

beforeEach(() => {
  vi.clearAllMocks()
  getCommentsAPI.mockResolvedValue({ data: page(3) })
  store.userInfo = { id: 7, status: 1 }
})

describe('CommentSection', () => {
  it('收起时不加载评论，展开后才加载', async () => {
    const wrapper = await mountSection(false)
    expect(getCommentsAPI).not.toHaveBeenCalled()
    expect(wrapper.find('.forum-comments').exists()).toBe(false)

    await wrapper.setProps({ open: true })
    await flushPromises()
    expect(getCommentsAPI).toHaveBeenCalledWith(100)
    expect(wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')).toHaveLength(2)
  })

  it('回复显示在对应的一级评论下面，并写明回复的是谁', async () => {
    const wrapper = await mountSection(true)
    const tops = wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')
    expect(tops[0].findAll('.forum-comment-list--replies > .forum-comment')).toHaveLength(1)
    expect(tops[0].text()).toContain('回复 用户2')
    expect(tops[1].findAll('.forum-comment-list--replies > .forum-comment')).toHaveLength(0)
  })

  it('回复下面没有"回复"按钮', async () => {
    const wrapper = await mountSection(true)
    const reply = wrapper.find('.forum-comment-list--replies > .forum-comment')
    // 「回复 用户2」是文字说明；要确认的是没有可以点的「回复」按钮
    expect(reply.findAll('button').some((b) => b.text().trim() === '回复')).toBe(false)
  })

  it('别人不能编辑或删除我的评论；我能编辑和删除自己的；管理员能删除任何评论', async () => {
    const wrapper = await mountSection(true)
    const texts = wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment').map((c) => c.text())
    expect(texts[0]).not.toContain('编辑')
    expect(texts[0]).not.toContain('删除')
    expect(texts[1]).toContain('编辑')
    expect(texts[1]).toContain('删除')

    store.userInfo = { id: 99, status: 2 }
    const asAdmin = await mountSection(true)
    expect(asAdmin.findAll('.forum-comments > .forum-comment-list > .forum-comment')[0].text()).toContain('删除')
  })

  it('已删除且还有回复的一级评论显示占位，没有操作按钮', async () => {
    getCommentsAPI.mockResolvedValue({ data: page(1).map((c) => (c.id === 1 ? { ...c, deleted: true, content: '' } : c)) })
    const wrapper = await mountSection(true)
    const first = wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')[0]
    expect(first.text()).toContain('评论已删除')
    expect(first.findAll('button').some((b) => b.text().trim() === '回复')).toBe(false)
  })

  it('加载失败时显示重试，不会显示成"还没有评论"', async () => {
    getCommentsAPI.mockRejectedValueOnce(new Error('network'))
    const wrapper = await mountSection(true)
    expect(wrapper.text()).toContain('评论加载失败')
    expect(wrapper.text()).not.toContain('还没有评论')

    await wrapper.find('.forum-comments__state button').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')).toHaveLength(2)
  })

  it('内容为空时不能发布；发表后追加到列表末尾并通知父组件计数加 1', async () => {
    publishCommentAPI.mockResolvedValue({ data: comment(9, null, 7) })
    const wrapper = await mountSection(true)
    const submit = wrapper.find('.forum-comment-form button[type=submit]')
    expect(submit.element.disabled).toBe(true)

    await type(wrapper, '新评论')
    await wrapper.find('form.forum-comment-form').trigger('submit')
    await flushPromises()

    expect(publishCommentAPI).toHaveBeenCalledWith(100, '新评论', null)
    expect(wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')).toHaveLength(3)
    expect(wrapper.emitted('count-change')[0][0]).toBe(1)
    expect(wrapper.find('textarea').element.value).toBe('')
  })

  it('点"回复"后发表的是回复，归到那条评论下面，计数加 1', async () => {
    publishCommentAPI.mockResolvedValue({ data: comment(9, 1, 7, { replyToName: '用户2', content: '我的回复' }) })
    const wrapper = await mountSection(true)
    await wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')[0].findAll('.forum-comment__actions button')
      .filter((b) => b.text() === '回复')[0].trigger('click')

    expect(wrapper.find('textarea').attributes('placeholder')).toContain('回复 用户2')
    await type(wrapper, '我的回复')
    await wrapper.find('form.forum-comment-form').trigger('submit')
    await flushPromises()

    expect(publishCommentAPI).toHaveBeenCalledWith(100, '我的回复', 1)
    const replies = wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')[0].findAll('.forum-comment-list--replies > .forum-comment')
    expect(replies).toHaveLength(2)
    expect(wrapper.emitted('count-change')[0][0]).toBe(1)
  })

  it('发布失败时保留输入内容', async () => {
    publishCommentAPI.mockRejectedValue(new Error('cooldown'))
    const wrapper = await mountSection(true)
    await type(wrapper, '刚注册就想评论')
    await wrapper.find('form.forum-comment-form').trigger('submit')
    await flushPromises()
    expect(wrapper.find('textarea').element.value).toBe('刚注册就想评论')
  })

  it('编辑：保存后内容更新，显示"已编辑"', async () => {
    updateCommentAPI.mockResolvedValue({ data: comment(3, null, 7, { content: '改过的', edited: true }) })
    const wrapper = await mountSection(true)
    const mine = wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')[1]
    await mine.findAll('.forum-comment__actions button').filter((b) => b.text() === '编辑')[0].trigger('click')

    const box = mine.find('.forum-comment__edit textarea')
    expect(box.element.value).toBe('评论 3')
    await box.setValue('改过的')
    await mine.find('form.forum-comment__edit').trigger('submit')
    await flushPromises()

    expect(updateCommentAPI).toHaveBeenCalledWith(100, 3, '改过的')
    expect(mine.text()).toContain('改过的')
    expect(mine.text()).toContain('已编辑')
    expect(mine.find('.forum-comment__edit').exists()).toBe(false)
  })

  it('删除：需要确认；没有回复的一级评论直接从列表移除，计数减 1', async () => {
    ElMessageBox.confirm.mockResolvedValue('confirm')
    deleteCommentAPI.mockResolvedValue({ data: null })
    const wrapper = await mountSection(true)
    const mine = () => wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')[1]
    await mine().findAll('.forum-comment__actions button').filter((b) => b.text() === '删除')[0].trigger('click')
    await flushPromises()

    expect(deleteCommentAPI).toHaveBeenCalledWith(100, 3)
    expect(wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')).toHaveLength(1)
    expect(wrapper.emitted('count-change')[0][0]).toBe(-1)
  })

  it('删除：点了取消不会调用删除接口', async () => {
    ElMessageBox.confirm.mockRejectedValue('cancel')
    const wrapper = await mountSection(true)
    const mine = wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')[1]
    await mine.findAll('.forum-comment__actions button').filter((b) => b.text() === '删除')[0].trigger('click')
    await flushPromises()
    expect(deleteCommentAPI).not.toHaveBeenCalled()
  })

  it('删除：下面还有回复的一级评论保留为"评论已删除"占位', async () => {
    store.userInfo = { id: 99, status: 2 }
    ElMessageBox.confirm.mockResolvedValue('confirm')
    deleteCommentAPI.mockResolvedValue({ data: null })
    const wrapper = await mountSection(true)
    const first = () => wrapper.findAll('.forum-comments > .forum-comment-list > .forum-comment')[0]
    await first().findAll('.forum-comment__actions button').filter((b) => b.text() === '删除')[0].trigger('click')
    await flushPromises()

    expect(first().text()).toContain('评论已删除')
    expect(first().findAll('.forum-comment-list--replies > .forum-comment')).toHaveLength(1)
  })

  it('一条评论都没有时提示来说两句', async () => {
    getCommentsAPI.mockResolvedValue({ data: [] })
    const wrapper = await mountSection(true)
    expect(wrapper.text()).toContain('还没有评论')
  })
})
