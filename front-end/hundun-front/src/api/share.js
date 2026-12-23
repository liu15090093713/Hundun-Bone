import request from '@/utils/request.js'

// ---------- 查询 ----------

// 时间流
export const getFeedAPI = async (page = 1, size = 20) => {
  return await request.get('/share/feed', { params: { page, size } })
}

// 某个用户的分享
export const getUserSharesAPI = async (userId, page = 1, size = 20) => {
  return await request.get(`/share/user/${userId}`, { params: { page, size } })
}

// 当前用户的收藏
export const getFavoritesAPI = async (page = 1, size = 20) => {
  return await request.get('/share/favorites', { params: { page, size } })
}

// 搜索分享：标题、简介、正文、链接，或作者的昵称、用户名。多个关键词用空格分隔
export const searchSharesAPI = async (keyword, page = 1, size = 20) => {
  return await request.get('/share/search', { params: { q: keyword, page, size } })
}

// 已删除的分享（管理员）
export const getDeletedSharesAPI = async (page = 1, size = 20) => {
  return await request.get('/admin/share/deleted', { params: { page, size } })
}

// 链接预览：{ title, summary, existingUsername }。后端最多抓取 3 秒，放宽超时
export const previewUrlAPI = async (url) => {
  return await request.get('/share/preview', { params: { url }, timeout: 8000 })
}

// ---------- 发布 / 修改 / 删除 ----------

export const publishShareAPI = async (dto) => {
  return await request.post('/share', dto)
}

export const updateShareAPI = async (id, dto) => {
  return await request.put(`/share/${id}`, dto)
}

export const deleteShareAPI = async (id) => {
  return await request.delete(`/share/${id}`)
}

export const restoreShareAPI = async (id) => {
  return await request.put(`/admin/share/${id}/restore`)
}

// ---------- 图片 / 视频 ----------

// 选中文件后立即上传，此时还没发布；发布/编辑时再带上返回的 token。
// type：1-图片 2-视频。大文件走专用超时，onProgress 接收 0~100
const UPLOAD_TIMEOUT = 300000
export const uploadShareMediaAPI = async (file, type, onProgress) => {
  const form = new FormData()
  form.append('file', file)
  form.append('type', type)
  return await request.post('/share/media', form, {
    // 请求实例默认声明的是 JSON，这里必须改回表单类型；分隔符由浏览器自动补上
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: UPLOAD_TIMEOUT,
    onUploadProgress: (event) => {
      if (typeof onProgress !== 'function') return
      const total = event.total || file.size || 0
      if (total > 0) {
        onProgress(Math.min(100, Math.round((event.loaded / total) * 100)))
      }
    }
  })
}

// 删除刚上传、还没发布的媒体（已发布的媒体要通过编辑分享来移除）
export const deleteShareMediaAPI = async (token) => {
  return await request.delete(`/share/media/${token}`)
}

// ---------- 点赞 / 收藏 ----------

export const likeShareAPI = async (id) => {
  return await request.post(`/share/${id}/like`)
}

export const unlikeShareAPI = async (id) => {
  return await request.delete(`/share/${id}/like`)
}

export const favoriteShareAPI = async (id) => {
  return await request.post(`/share/${id}/favorite`)
}

export const unfavoriteShareAPI = async (id) => {
  return await request.delete(`/share/${id}/favorite`)
}

// ---------- 评论（两层：一级评论 + 回复） ----------

// 返回一级评论数组，每条的 replies 是它的回复
export const getCommentsAPI = async (shareId) => {
  return await request.get(`/share/${shareId}/comments`)
}

// parentId 不传表示评论分享本身；传一级评论的 id 表示回复它
export const publishCommentAPI = async (shareId, content, parentId = null) => {
  return await request.post(`/share/${shareId}/comments`, { content, parentId })
}

export const updateCommentAPI = async (shareId, commentId, content) => {
  return await request.put(`/share/${shareId}/comments/${commentId}`, { content })
}

export const deleteCommentAPI = async (shareId, commentId) => {
  return await request.delete(`/share/${shareId}/comments/${commentId}`)
}
