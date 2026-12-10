import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ShareList from '@/views/share/ShareList.vue'
import ShareCard from '@/views/share/ShareCard.vue'

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))
vi.mock('element-plus', () => ({ ElMessage: { success: vi.fn() }, ElMessageBox: { confirm: vi.fn() } }))
vi.mock('@/stores/user.js', () => ({
  useUserStore: () => ({ userInfo: { id: 1, status: 1 } })
}))
vi.mock('@/api/share.js', () => ({
  likeShareAPI: vi.fn(), unlikeShareAPI: vi.fn(),
  favoriteShareAPI: vi.fn(), unfavoriteShareAPI: vi.fn(),
  deleteShareAPI: vi.fn()
}))

const stubs = { ElIcon: true, 'el-icon': true }
const page = (list, total = list.length, hasMore = false) => ({ data: { list, total, hasMore, page: 1, size: 20 } })
const share = (id, createdAt, extra = {}) => ({
  id, userId: 2, type: 2, content: `分享 ${id}`, likeCount: 0, liked: false, favorited: false,
  createdAt, author: { id: 2, username: 'alice', nickname: 'Alice' }, ...extra
})

// 固定"现在"，保证日期分组的结果稳定
const NOW = new Date('2026-12-09T15:00:00')
const at = (y, m, d, h = 12) => new Date(y, m - 1, d, h).toISOString()

describe('ShareList', () => {
  beforeEach(() => {
    // 只接管 Date，不接管定时器，否则测试工具里的 flushPromises 会卡住
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(NOW)
  })

  const mountList = async (fetcher, props = {}, slots = {}) => {
    const wrapper = mount(ShareList, { props: { fetcher, ...props }, slots, global: { stubs } })
    await flushPromises()
    return wrapper
  }

  it('按天分段：日期标记出现在每段的最前面', async () => {
    const fetcher = vi.fn().mockResolvedValue(page([
      share(1, at(2026, 12, 9)),
      share(2, at(2026, 12, 9, 9)),
      share(3, at(2026, 12, 8)),
      share(4, at(2026, 12, 1))
    ]))
    const wrapper = await mountList(fetcher)

    const days = wrapper.findAll('.forum-day').map((d) => d.text())
    expect(days).toEqual(['今天', '昨天', '12 月 1 日'])
    expect(wrapper.findAllComponents(ShareCard)).toHaveLength(4)
    expect(fetcher).toHaveBeenCalledWith(1, 20)
  })

  it('第一页没加载到内容时显示空状态，并且不画时间线', async () => {
    const wrapper = await mountList(vi.fn().mockResolvedValue(page([])), {}, { empty: '<p class="empty-hint">还没有分享</p>' })

    expect(wrapper.find('.forum-feed').exists()).toBe(false)
    expect(wrapper.find('.empty-hint').text()).toBe('还没有分享')
  })

  it('还有下一页时显示"加载更多"，点击后追加到列表末尾', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce(page([share(1, at(2026, 12, 9))], 2, true))
      .mockResolvedValueOnce(page([share(2, at(2026, 12, 8))], 2, false))
    const wrapper = await mountList(fetcher)

    const more = wrapper.find('.forum-more button')
    expect(more.exists()).toBe(true)
    expect(more.text()).toBe('加载更多')

    await more.trigger('click')
    await flushPromises()
    expect(fetcher).toHaveBeenLastCalledWith(2, 20)
    expect(wrapper.findAllComponents(ShareCard)).toHaveLength(2)
    expect(wrapper.text()).toContain('共 2 条')
  })

  it('加载失败时显示重试，不会把页面留在空白', async () => {
    const fetcher = vi.fn().mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce(page([share(1, at(2026, 12, 9))]))
    const wrapper = await mountList(fetcher)
    expect(wrapper.text()).toContain('加载失败')

    await wrapper.find('.forum-more button').trigger('click')
    await flushPromises()
    expect(wrapper.findAllComponents(ShareCard)).toHaveLength(1)
  })

  it('新发布的分享插到最前面，删除后从列表移除并更新总数', async () => {
    const wrapper = await mountList(vi.fn().mockResolvedValue(page([share(1, at(2026, 12, 9, 10))])))
    const list = wrapper.vm

    list.prepend(share(9, at(2026, 12, 9, 14)))
    await flushPromises()
    expect(wrapper.findAllComponents(ShareCard).map((c) => c.props('share').id)).toEqual([9, 1])
    expect(wrapper.text()).toContain('共 2 条')

    wrapper.findComponent(ShareCard).vm.$emit('deleted', 9)
    await flushPromises()
    expect(wrapper.findAllComponents(ShareCard).map((c) => c.props('share').id)).toEqual([1])
  })

  it('点赞/收藏状态变化时会通知父组件（收藏页靠它知道"取消收藏"发生了）', async () => {
    const wrapper = await mountList(vi.fn().mockResolvedValue(page([share(1, at(2026, 12, 9, 10)), share(2, at(2026, 12, 9, 9))])))
    wrapper.findAllComponents(ShareCard)[1].vm.$emit('reaction', { ...share(2, ''), favorited: false })
    await flushPromises()
    expect(wrapper.emitted('reaction')[0][0]).toMatchObject({ id: 2, favorited: false })

    wrapper.vm.remove(2)
    await flushPromises()
    expect(wrapper.findAllComponents(ShareCard).map((c) => c.props('share').id)).toEqual([1])
  })

  it('ensureLoaded：目标不在第一页时继续向后加载，直到找到为止', async () => {
    const fetcher = vi.fn()
      .mockResolvedValueOnce(page([share(1, at(2026, 12, 9))], 3, true))
      .mockResolvedValueOnce(page([share(2, at(2026, 12, 8))], 3, true))
      .mockResolvedValueOnce(page([share(3, at(2026, 12, 7))], 3, false))
    const wrapper = await mountList(fetcher)

    expect(await wrapper.vm.ensureLoaded(3)).toBe(true)
    expect(fetcher).toHaveBeenCalledTimes(3)
    expect(wrapper.findAllComponents(ShareCard)).toHaveLength(3)
  })

  it('ensureLoaded：目标就在第一页时不再发请求', async () => {
    const fetcher = vi.fn().mockResolvedValue(page([share(1, at(2026, 12, 9))]))
    const wrapper = await mountList(fetcher)

    expect(await wrapper.vm.ensureLoaded(1)).toBe(true)
    expect(fetcher).toHaveBeenCalledTimes(1)
  })

  it('ensureLoaded：翻到底也没有时返回 false，不再继续请求', async () => {
    const fetcher = vi.fn().mockResolvedValue(page([share(1, at(2026, 12, 9))]))
    const wrapper = await mountList(fetcher)

    expect(await wrapper.vm.ensureLoaded(99)).toBe(false)
    expect(fetcher).toHaveBeenCalledTimes(1)
  })

  it('focus 只会传给指定的那条分享（从通知跳转过来时标出它）', async () => {
    const wrapper = await mountList(vi.fn().mockResolvedValue(page([share(1, at(2026, 12, 9)), share(2, at(2026, 12, 9, 9))])))
    await wrapper.setProps({ focus: { shareId: 2, commentId: 9 } })

    const cards = wrapper.findAllComponents(ShareCard)
    expect(cards[0].props('focus')).toBeNull()
    expect(cards[1].props('focus')).toEqual({ shareId: 2, commentId: 9 })
  })

  it('点赞后只替换那一条的状态', async () => {
    const wrapper = await mountList(vi.fn().mockResolvedValue(page([share(1, at(2026, 12, 9, 10)), share(2, at(2026, 12, 9, 9))])))
    wrapper.findAllComponents(ShareCard)[1].vm.$emit('reaction', { ...share(2, ''), liked: true, likeCount: 5 })
    await flushPromises()
    const cards = wrapper.findAllComponents(ShareCard)
    expect(cards[1].props('share')).toMatchObject({ liked: true, likeCount: 5 })
    expect(cards[0].props('share').liked).toBe(false)
  })
})
