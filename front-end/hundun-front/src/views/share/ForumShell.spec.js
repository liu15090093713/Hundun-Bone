import { mount } from '@vue/test-utils'
import { describe, expect, it, vi } from 'vitest'
import ForumShell from '@/views/share/ForumShell.vue'

const push = vi.fn()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))

const stubs = { ElIcon: true, 'el-icon': true }

describe('ForumShell', () => {
  it('首页用法：没有标题和返回按钮，主栏和侧栏都在', () => {
    const wrapper = mount(ForumShell, {
      slots: { default: '<p class="main">主栏内容</p>', aside: '<p class="side">侧栏内容</p>' },
      global: { stubs }
    })
    expect(wrapper.find('.forum__head').exists()).toBe(false)
    expect(wrapper.find('.forum__back').exists()).toBe(false)
    expect(wrapper.find('.main').text()).toBe('主栏内容')
    expect(wrapper.find('.side').text()).toBe('侧栏内容')
  })

  it('子页面用法：显示标题、说明和返回按钮，点返回会回到分享广场', async () => {
    const wrapper = mount(ForumShell, {
      props: { title: '我的收藏', subtitle: '共 3 条', backTo: '/user/feed' },
      slots: { default: '<p>内容</p>' },
      global: { stubs }
    })
    expect(wrapper.find('h1').text()).toBe('我的收藏')
    expect(wrapper.find('.forum__head p').text()).toBe('共 3 条')

    await wrapper.find('.forum__back button').trigger('click')
    expect(push).toHaveBeenCalledWith('/user/feed')
  })

  it('没有侧栏内容时不渲染侧栏，主栏占满一行', () => {
    const wrapper = mount(ForumShell, { slots: { default: '<p>内容</p>' }, global: { stubs } })
    expect(wrapper.find('.forum__aside').exists()).toBe(false)
  })
})
