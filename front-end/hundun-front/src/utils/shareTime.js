// 时间展示：一分钟内显示"刚刚"，一天内显示相对时间，更早显示日期
export const formatShareTime = (input) => {
  if (!input) return ''
  const time = new Date(String(input).replace(' ', 'T'))
  if (Number.isNaN(time.getTime())) return String(input)
  const diff = Date.now() - time.getTime()
  const minute = 60 * 1000
  const hour = 60 * minute
  const day = 24 * hour
  if (diff < minute) return '刚刚'
  if (diff < hour) return `${Math.floor(diff / minute)} 分钟前`
  if (diff < day) return `${Math.floor(diff / hour)} 小时前`
  if (diff < 30 * day) return `${Math.floor(diff / day)} 天前`
  const pad = (n) => String(n).padStart(2, '0')
  return `${time.getFullYear()}-${pad(time.getMonth() + 1)}-${pad(time.getDate())}`
}

// 头像：头像上传已移除，只有完整的 http(s) 地址才会被使用，否则返回 null（由调用方显示默认头像）
export const resolveAvatar = (avatarUrl) => {
  if (!avatarUrl) return null
  return /^https?:\/\//i.test(avatarUrl) ? avatarUrl : null
}
