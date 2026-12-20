import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import Search from '@/views/share/Search.vue'
import ForumShell from '@/views/share/ForumShell.vue'
import ShareList from '@/views/share/ShareList.vue'
import { searchSharesAPI } from '@/api/share.js'

const push = vi.fn()
let query = {}
vi.mock('vue-router', () => ({
  useRoute: () => ({ query }),
  useRouter: () => ({ push })
}))
vi.mock('element-plus', () => ({ ElMessage: { info: vi.fn() } }))
vi.mock('@/api/share.js', () => ({ searchSharesAPI: vi.fn() }))
// 结果里的每条分享会读取当前用户（判断能否编辑、删除），这里不需要真实的数据
vi.mock('@/stores/user.js', () => ({ useUserStore: () => ({ userInfo: { id: 1, status: 1 } }) }))

const stubs = {
  ElIcon: true,
  'el-icon': true,
  ForumShell: { props: ['title', 'subtitle', 'backTo'], template: '<div><slot /></div>' }
}
const page = (list, total = list.length) => ({ data: { list, total, hasMore: false, page: 1, size: 20 } })
const share = (id, content) => ({
  id, userId: 2, type: 2, content, likeCount: 0, liked: false, favorited: false,
  createdAt: '2026-12-20 10:00:00', author: { id: 2, username: 'alice', nickname: 'Alice' }
})

const mountPage = async () => {
  const wrapper = mount(Search, { global: { stubs } })
  await flushPromises()
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  query = {}
  searchSharesAPI.mockResolvedValue(page([]))
})

describe('Search', () => {
  it('没有关键词时提示输入，不请求接口', async () => {
    const wrapper = await mountPage()

    expect(wrapper.text()).toContain('想找什么？')
    expect(searchSharesAPI).not.toHaveBeenCalled()
  })

  it('带关键词进入时立即搜索，并显示关键词', async () => {
    query = { q: '开源 项目' }
    searchSharesAPI.mockResolvedValue(page([share(1, '一个开源项目')], 1))
    const wrapper = await mountPage()

    expect(searchSharesAPI).toHaveBeenCalledWith('开源 项目', 1, 20)
    expect(wrapper.findComponent(ForumShell).props('subtitle')).toBe('关键词：开源 项目')
    expect(wrapper.text()).toContain('一个开源项目')
  })

  it('输入关键词后提交：跳转到带关键词的网址（由路由重新加载结果）', async () => {
    const wrapper = await mountPage()

    await wrapper.find('input').setValue('  机器学习  ')
    await wrapper.find('form').trigger('submit')

    expect(push).toHaveBeenCalledWith({ path: '/user/search', query: { q: '机器学习' } })
  })

  it('只输入空格时不搜索', async () => {
    const wrapper = await mountPage()

    await wrapper.find('input').setValue('   ')
    await wrapper.find('form').trigger('submit')

    expect(push).not.toHaveBeenCalled()
    expect(searchSharesAPI).not.toHaveBeenCalled()
  })

  it('没有结果时显示提示', async () => {
    query = { q: '不存在的词' }
    const wrapper = await mountPage()

    expect(wrapper.findComponent(ShareList).exists()).toBe(true)
    expect(wrapper.text()).toContain('没有找到相关的分享')
  })

  it('加载失败时显示重试，不显示成"没有结果"', async () => {
    query = { q: '项目' }
    searchSharesAPI.mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce(page([share(1, '项目')]))
    const wrapper = await mountPage()
    expect(wrapper.text()).toContain('加载失败')
    expect(wrapper.text()).not.toContain('没有找到相关的分享')

    await wrapper.find('.forum-more button').trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('项目')
  })
})
