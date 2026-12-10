import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Notifications from '@/views/share/Notifications.vue'
import ForumShell from '@/views/share/ForumShell.vue'
import {
  getNotificationsAPI, markAllNotificationsReadAPI, markNotificationReadAPI
} from '@/api/notification.js'

const push = vi.fn()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
vi.mock('element-plus', () => ({ ElMessage: { info: vi.fn() } }))
vi.mock('@/api/notification.js', () => ({
  getNotificationsAPI: vi.fn(),
  getUnreadCountAPI: vi.fn(),
  markNotificationReadAPI: vi.fn(),
  markAllNotificationsReadAPI: vi.fn()
}))
const store = { unread: 2, refresh: vi.fn(), setUnread: vi.fn() }
vi.mock('@/stores/notification.js', () => ({ useNotificationStore: () => store }))

const stubs = {
  ElIcon: true,
  'el-icon': true,
  // 外壳只保留插口，但要声明属性，才能断言传给它的副标题
  ForumShell: { props: ['title', 'subtitle', 'backTo'], template: '<div><slot /></div>' }
}
const page = (list, total = list.length, hasMore = false) => ({ data: { list, total, hasMore, page: 1, size: 20 } })
const item = (id, type, extra = {}) => ({
  id, type, isRead: false, createdAt: '2026-12-10 09:30:00',
  actor: { id: 2, username: 'alice', nickname: '阿渡' },
  shareId: 100, shareTitle: '一个好项目', commentId: null, excerpt: null, ...extra
})

const mountPage = async () => {
  const wrapper = mount(Notifications, { global: { stubs } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  store.unread = 2
  markNotificationReadAPI.mockResolvedValue({})
  markAllNotificationsReadAPI.mockResolvedValue({})
})

describe('Notifications', () => {
  it('三种通知各用一句话说明发生了什么，评论和回复附带内容摘要', async () => {
    getNotificationsAPI.mockResolvedValue(page([
      item(1, 1, { isRead: true }),
      item(2, 2, { commentId: 9, excerpt: '写得不错' }),
      item(3, 3, { commentId: 10, excerpt: '同意你的看法' })
    ]))
    const wrapper = await mountPage()
    const items = wrapper.findAll('.forum-notice__item').map((el) => el.text())

    expect(items[0]).toContain('阿渡 赞了你的分享')
    expect(items[0]).toContain('「一个好项目」')
    expect(items[1]).toContain('阿渡 评论了你的分享')
    expect(items[1]).toContain('写得不错')
    expect(items[2]).toContain('阿渡 回复了你在下面这条分享里的评论')
    expect(items[2]).toContain('同意你的看法')
    // 昵称缺失时退回用户名
    expect(wrapper.findAll('.forum-notice__item--unread')).toHaveLength(2)
    expect(wrapper.findComponent(ForumShell).props('subtitle')).toBe('2 条未读')
  })

  it('昵称缺失时显示用户名', async () => {
    getNotificationsAPI.mockResolvedValue(page([item(1, 1, { actor: { id: 2, username: 'alice', nickname: '' } })]))
    const wrapper = await mountPage()
    expect(wrapper.find('.forum-notice__item').text()).toContain('alice 赞了你的分享')
  })

  it('点开未读的评论通知：标为已读、未读数减一，并跳到对应分享的对应评论', async () => {
    getNotificationsAPI.mockResolvedValue(page([item(1, 2, { commentId: 9 })]))
    const wrapper = await mountPage()

    await wrapper.find('.forum-notice__item').trigger('click')
    await flushPromises()

    expect(markNotificationReadAPI).toHaveBeenCalledWith(1)
    expect(store.setUnread).toHaveBeenCalledWith(1)
    expect(store.refresh).toHaveBeenCalled()
    expect(push).toHaveBeenCalledWith({ path: '/user/feed', query: { share: 100, comment: 9 } })
    expect(wrapper.findAll('.forum-notice__item--unread')).toHaveLength(0)
  })

  it('点开点赞通知只带分享 ID；已读的通知再点不会重复请求', async () => {
    getNotificationsAPI.mockResolvedValue(page([item(1, 1, { isRead: true })]))
    const wrapper = await mountPage()

    await wrapper.find('.forum-notice__item').trigger('click')
    await flushPromises()

    expect(markNotificationReadAPI).not.toHaveBeenCalled()
    expect(push).toHaveBeenCalledWith({ path: '/user/feed', query: { share: 100 } })
  })

  it('全部标为已读后，未读标记和按钮都消失，铃铛清零', async () => {
    getNotificationsAPI.mockResolvedValue(page([item(1, 1), item(2, 2, { commentId: 9 })]))
    const wrapper = await mountPage()

    await wrapper.find('.forum-notice__bar button').trigger('click')
    await flushPromises()

    expect(markAllNotificationsReadAPI).toHaveBeenCalledTimes(1)
    expect(wrapper.findAll('.forum-notice__item--unread')).toHaveLength(0)
    expect(store.setUnread).toHaveBeenCalledWith(0)
    expect(wrapper.find('.forum-notice__bar button').exists()).toBe(false)
    expect(wrapper.findComponent(ForumShell).props('subtitle')).toBe('共 2 条，没有未读')
  })

  it('还有下一页时显示"加载更多"并追加到列表末尾', async () => {
    getNotificationsAPI
      .mockResolvedValueOnce(page([item(1, 1)], 2, true))
      .mockResolvedValueOnce(page([item(2, 2)], 2, false))
    const wrapper = await mountPage()

    await wrapper.find('.forum-more button').trigger('click')
    await flushPromises()

    expect(getNotificationsAPI).toHaveBeenLastCalledWith(2, 20)
    expect(wrapper.findAll('.forum-notice__item')).toHaveLength(2)
    expect(wrapper.text()).toContain('已经到底了，共 2 条')
  })

  it('没有通知时显示空状态；加载失败时显示重试而不是空状态', async () => {
    getNotificationsAPI.mockResolvedValueOnce(page([]))
    let wrapper = await mountPage()
    expect(wrapper.text()).toContain('还没有通知')

    getNotificationsAPI.mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce(page([item(1, 1)]))
    wrapper = await mountPage()
    expect(wrapper.text()).toContain('加载失败')
    expect(wrapper.text()).not.toContain('还没有通知')

    await wrapper.find('.forum-more button').trigger('click')
    await flushPromises()
    expect(wrapper.findAll('.forum-notice__item')).toHaveLength(1)
  })
})
