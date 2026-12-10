import request from '@/utils/request.js'

// ---------- 站内通知：被赞、被评论、被回复 ----------

// 当前用户的通知，新的在前。data = { list, total, hasMore }
export const getNotificationsAPI = async (page = 1, size = 20) => {
  return await request.get('/share/notifications', { params: { page, size } })
}

// 未读数。顶栏会定时请求，网络出错时不弹错误提示
export const getUnreadCountAPI = async () => {
  return await request.get('/share/notifications/unread-count', { skipDefaultErrorHandling: true })
}

// 把某条通知标为已读
export const markNotificationReadAPI = async (id) => {
  return await request.put(`/share/notifications/${id}/read`)
}

// 全部标为已读
export const markAllNotificationsReadAPI = async () => {
  return await request.put('/share/notifications/read-all')
}
