import { ref } from 'vue'
import { defineStore } from 'pinia'
import { getUnreadCountAPI } from '@/api/notification.js'

// 顶栏铃铛上的未读数。多处（铃铛定时刷新、通知页标记已读）共用这一份状态
export const useNotificationStore = defineStore('notification', () => {
  const unread = ref(0)
  let inflight = null

  // 拉取未读数；同一时刻只发一个请求。失败时保留上一次的数字
  const refresh = () => {
    if (inflight) return inflight
    inflight = getUnreadCountAPI()
      .then((res) => {
        unread.value = Number(res.data) || 0
      })
      .catch(() => {})
      .finally(() => {
        inflight = null
      })
    return inflight
  }

  const setUnread = (value) => {
    unread.value = Math.max(0, Number(value) || 0)
  }

  return { unread, refresh, setUnread }
})
