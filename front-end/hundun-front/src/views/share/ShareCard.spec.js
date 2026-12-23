import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ElMessageBox } from 'element-plus'
import ShareCard from '@/views/share/ShareCard.vue'
import { deleteShareAPI, favoriteShareAPI, likeShareAPI, unfavoriteShareAPI, unlikeShareAPI } from '@/api/share.js'

const push = vi.fn()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
vi.mock('element-plus', () => ({ ElMessage: { success: vi.fn() }, ElMessageBox: { confirm: vi.fn() } }))
vi.mock('@/api/share.js', () => ({
  likeShareAPI: vi.fn(), unlikeShareAPI: vi.fn(),
  favoriteShareAPI: vi.fn(), unfavoriteShareAPI: vi.fn(),
  deleteShareAPI: vi.fn()
}))

const store = { userInfo: { id: 1, status: 1 } }
vi.mock('@/stores/user.js', () => ({ useUserStore: () => store }))

const stubs = { ElIcon: true, 'el-icon': true }
const link = (extra = {}) => ({
  id: 10, userId: 2, type: 1, url: 'https://example.com/page', title: '一个网页', summary: '简介', content: '推荐语',
  likeCount: 2, liked: false, favorited: false, createdAt: '2026-12-09 10:00:00',
  author: { id: 2, username: 'alice', nickname: 'Alice' }, ...extra
})
const image = (token, extra = {}) => ({ token, url: `/api/media/${token}`, type: 1, ...extra })
const videoMedia = (token) => ({ token, url: `/api/media/${token}`, type: 2 })
const textShare = (extra = {}) => ({
  id: 3, userId: 2, type: 2, content: '', likeCount: 0, createdAt: '2026-12-09 10:00:00', ...extra
})
const mountCard = async (share, isAdmin = false) => {
  store.userInfo = { id: 1, status: isAdmin ? 2 : 1 }
  const wrapper = mount(ShareCard, { props: { share }, global: { stubs } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ShareCard', () => {
  it('链接分享：标题是指向网址的新窗口链接，并显示域名、简介和推荐语', async () => {
    const wrapper = await mountCard(link())
    const title = wrapper.find('a.forum-entry__title')
    expect(title.attributes('href')).toBe('https://example.com/page')
    expect(title.attributes('target')).toBe('_blank')
    expect(title.attributes('rel')).toContain('noopener')
    expect(wrapper.find('.forum-entry__host').text()).toBe('example.com')
    expect(wrapper.find('.forum-entry__note').text()).toBe('简介')
    expect(wrapper.find('.forum-entry__text').text()).toBe('推荐语')
  })

  it('不是 http(s) 的网址不会被渲染成可点击的链接', async () => {
    const wrapper = await mountCard(link({ url: 'javascript:alert(1)', title: '坏链接' }))
    expect(wrapper.find('a.forum-entry__title').exists()).toBe(false)
    expect(wrapper.text()).toContain('坏链接')
  })

  it('纯文字分享没有标题和域名', async () => {
    const wrapper = await mountCard({ id: 1, userId: 2, type: 2, content: '一句话', likeCount: 0, createdAt: '2026-12-09 10:00:00' })
    expect(wrapper.find('.forum-entry__title').exists()).toBe(false)
    expect(wrapper.find('.forum-entry__text').text()).toBe('一句话')
  })

  it('点赞：调用接口后用返回的状态更新自己', async () => {
    likeShareAPI.mockResolvedValue({ data: { liked: true, favorited: false, likeCount: 3 } })
    const wrapper = await mountCard(link())
    await wrapper.findAll('.forum-act')[0].trigger('click')
    await flushPromises()

    expect(likeShareAPI).toHaveBeenCalledWith(10)
    const emitted = wrapper.emitted('reaction')[0][0]
    expect(emitted).toMatchObject({ id: 10, liked: true, likeCount: 3 })
  })

  it('取消收藏：调用对应的接口', async () => {
    unfavoriteShareAPI.mockResolvedValue({ data: { liked: false, favorited: false, likeCount: 2 } })
    const wrapper = await mountCard(link({ favorited: true }))
    await wrapper.findAll('.forum-act')[1].trigger('click')
    await flushPromises()

    expect(unfavoriteShareAPI).toHaveBeenCalledWith(10)
    expect(wrapper.emitted('reaction')[0][0].favorited).toBe(false)
  })

  it('接口报错时按钮状态保持不变', async () => {
    likeShareAPI.mockRejectedValue(new Error('boom'))
    const wrapper = await mountCard(link())
    await wrapper.findAll('.forum-act')[0].trigger('click')
    await flushPromises()

    expect(wrapper.emitted('reaction')).toBeUndefined()
    expect(wrapper.find('.forum-act').attributes('aria-pressed')).toBe('false')
  })

  it('普通用户看不到别人分享的编辑和删除按钮', async () => {
    const wrapper = await mountCard(link())
    const labels = wrapper.findAll('.forum-act').map((b) => b.text())
    expect(labels.some((t) => t.includes('编辑'))).toBe(false)
    expect(labels.some((t) => t.includes('删除'))).toBe(false)
  })

  it('作者可以编辑和删除自己的分享；删除需要确认', async () => {
    ElMessageBox.confirm.mockResolvedValue('confirm')
    deleteShareAPI.mockResolvedValue({ data: null })
    const wrapper = await mountCard(link({ userId: 1 }))

    const actions = wrapper.findAll('.forum-act')
    expect(actions.map((b) => b.text())).toEqual(expect.arrayContaining([expect.stringContaining('编辑'), '删除']))

    await actions[actions.length - 1].trigger('click')
    await flushPromises()
    expect(ElMessageBox.confirm).toHaveBeenCalled()
    expect(deleteShareAPI).toHaveBeenCalledWith(10)
    expect(wrapper.emitted('deleted')[0][0]).toBe(10)
  })

  it('管理员可以删除别人的分享，但不能编辑', async () => {
    const wrapper = await mountCard(link(), true)
    const labels = wrapper.findAll('.forum-act').map((b) => b.text())
    expect(labels.some((t) => t.includes('编辑'))).toBe(false)
    expect(labels.some((t) => t === '删除')).toBe(true)
  })

  it('删除确认框点了取消，不会调用删除接口', async () => {
    ElMessageBox.confirm.mockRejectedValue('cancel')
    const wrapper = await mountCard(link({ userId: 1 }))
    await wrapper.findAll('.forum-act').filter((b) => b.text() === '删除')[0].trigger('click')
    await flushPromises()
    expect(deleteShareAPI).not.toHaveBeenCalled()
  })

  it('点作者名字会跳到作者的主页', async () => {
    const wrapper = await mountCard(link())
    await wrapper.find('.forum-entry__author').trigger('click')
    expect(push).toHaveBeenCalledWith('/user/shares/2')
  })

  it('在作者主页里不重复显示作者名字', async () => {
    const wrapper = mount(ShareCard, { props: { share: link(), showAuthor: false }, global: { stubs } })
    expect(wrapper.find('.forum-entry__author').exists()).toBe(false)
  })

  it('点赞和收藏的按钮带有"已选中"状态，读屏软件能读出来', async () => {
    const wrapper = await mountCard(link({ liked: true, favorited: true }))
    const pressed = wrapper.findAll('.forum-act').map((b) => b.attributes('aria-pressed'))
    expect(pressed.slice(0, 2)).toEqual(['true', 'true'])
    expect(wrapper.text()).toContain('已赞')
    expect(wrapper.text()).toContain('已收藏')
  })

  it('只发图片、正文为空时不渲染空段落，单图按大图展示', async () => {
    const wrapper = await mountCard(textShare({ media: [image('a', { width: 800, height: 600 })] }))
    expect(wrapper.find('.forum-entry__text').exists()).toBe(false)
    expect(wrapper.find('.forum-media--single').exists()).toBe(true)
    const img = wrapper.find('.forum-media__item img')
    expect(img.attributes('src')).toBe('/api/media/a')
    expect(img.attributes('loading')).toBe('lazy')
  })

  it('多图按网格展示，点击打开预览并能左右切换、循环，ESC 关闭', async () => {
    const wrapper = await mountCard(textShare({
      content: '三张图',
      media: [image('a'), image('b'), image('c')]
    }))
    expect(wrapper.findAll('.forum-media__item')).toHaveLength(3)

    await wrapper.findAll('.forum-media__item')[1].trigger('click')
    expect(wrapper.find('.forum-viewer__image').attributes('src')).toBe('/api/media/b')
    expect(wrapper.find('.forum-viewer__count').text()).toBe('2 / 3')

    await wrapper.find('.forum-viewer__nav--next').trigger('click')
    expect(wrapper.find('.forum-viewer__image').attributes('src')).toBe('/api/media/c')

    await wrapper.find('.forum-viewer__nav--next').trigger('click')
    expect(wrapper.find('.forum-viewer__image').attributes('src')).toBe('/api/media/a')
    expect(wrapper.find('.forum-viewer__count').text()).toBe('1 / 3')

    await wrapper.find('.forum-viewer__nav--prev').trigger('click')
    expect(wrapper.find('.forum-viewer__image').attributes('src')).toBe('/api/media/c')

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    await flushPromises()
    expect(wrapper.find('.forum-viewer').exists()).toBe(false)
    wrapper.unmount()
  })

  it('单图预览没有左右切换按钮和计数，点遮罩可以关闭', async () => {
    const wrapper = await mountCard(textShare({ media: [image('only')] }))
    await wrapper.find('.forum-media__item').trigger('click')

    expect(wrapper.find('.forum-viewer').exists()).toBe(true)
    expect(wrapper.find('.forum-viewer__nav').exists()).toBe(false)
    expect(wrapper.find('.forum-viewer__count').exists()).toBe(false)

    await wrapper.find('.forum-viewer').trigger('click')
    expect(wrapper.find('.forum-viewer').exists()).toBe(false)
  })

  it('视频分享用原生播放器展示', async () => {
    const wrapper = await mountCard(textShare({ content: '看视频', media: [videoMedia('v1')] }))
    const video = wrapper.find('.forum-media--video video')
    expect(video.exists()).toBe(true)
    expect(video.attributes('src')).toBe('/api/media/v1')
    expect(video.attributes('controls')).toBeDefined()
    expect(wrapper.find('.forum-media__item').exists()).toBe(false)
  })

  it('链接分享也能附带图片，标题与推荐语照常显示', async () => {
    const wrapper = await mountCard(link({ media: [image('m1')] }))
    expect(wrapper.find('a.forum-entry__title').text()).toBe('一个网页')
    expect(wrapper.find('.forum-entry__text').text()).toBe('推荐语')
    expect(wrapper.find('.forum-media__item img').attributes('src')).toBe('/api/media/m1')
  })

  it('带媒体时点赞、收藏、评论仍然是前三个操作按钮', async () => {
    const wrapper = await mountCard(textShare({
      media: [image('a'), image('b')],
      likeCount: 2,
      author: { id: 2, username: 'alice', nickname: 'Alice' }
    }))
    const actions = wrapper.findAll('.forum-act')
    expect(actions[0].text()).toContain('赞')
    expect(actions[1].text()).toContain('收藏')
    expect(actions[2].text()).toContain('评论')
  })
})
