import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { getUnreadCountAPI } from '@/api/notification.js'
import { useNotificationStore } from '@/stores/notification.js'

vi.mock('@/api/notification.js', () => ({ getUnreadCountAPI: vi.fn() }))

describe('notification store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('未读数以后端返回为准', async () => {
    getUnreadCountAPI.mockResolvedValue({ data: 3 })
    const store = useNotificationStore()
    expect(store.unread).toBe(0)

    await store.refresh()
    expect(store.unread).toBe(3)
  })

  it('同一时刻的多次刷新只发一个请求', async () => {
    getUnreadCountAPI.mockResolvedValue({ data: 5 })
    const store = useNotificationStore()

    await Promise.all([store.refresh(), store.refresh(), store.refresh()])
    expect(getUnreadCountAPI).toHaveBeenCalledTimes(1)
    expect(store.unread).toBe(5)
  })

  it('请求失败时保留上一次的数字，不抛错', async () => {
    const store = useNotificationStore()
    getUnreadCountAPI.mockResolvedValueOnce({ data: 2 })
    await store.refresh()

    getUnreadCountAPI.mockRejectedValueOnce(new Error('network'))
    await expect(store.refresh()).resolves.toBeUndefined()
    expect(store.unread).toBe(2)
  })

  it('setUnread 不会把数字减到负数', () => {
    const store = useNotificationStore()
    store.setUnread(-1)
    expect(store.unread).toBe(0)
  })
})
