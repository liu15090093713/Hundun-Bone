import { describe, expect, it } from 'vitest'
import { formatShareTime, resolveAvatar } from '@/utils/shareTime.js'

const minute = 60 * 1000
const hour = 60 * minute
const day = 24 * hour

// 以当前时间为基准造一个时间字符串（后端返回 "2026-12-08 21:00:00" 这种格式）
const ago = (ms) => {
  const d = new Date(Date.now() - ms)
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

describe('formatShareTime', () => {
  it('一分钟内显示刚刚', () => {
    expect(formatShareTime(ago(20 * 1000))).toBe('刚刚')
  })

  it('一天内显示相对时间', () => {
    expect(formatShareTime(ago(5 * minute))).toBe('5 分钟前')
    expect(formatShareTime(ago(3 * hour))).toBe('3 小时前')
  })

  it('三十天内显示几天前，更早显示日期', () => {
    expect(formatShareTime(ago(2 * day))).toBe('2 天前')
    expect(formatShareTime(ago(45 * day))).toMatch(/^\d{4}-\d{2}-\d{2}$/)
  })

  it('空值或无法解析的值不会报错', () => {
    expect(formatShareTime('')).toBe('')
    expect(formatShareTime(null)).toBe('')
    expect(formatShareTime('不是时间')).toBe('不是时间')
  })
})

describe('resolveAvatar', () => {
  it('只有完整的 http(s) 地址才会被使用', () => {
    expect(resolveAvatar('https://example.com/a.png')).toBe('https://example.com/a.png')
    expect(resolveAvatar('http://example.com/a.png')).toBe('http://example.com/a.png')
  })

  it('其他情况返回 null，由调用方显示默认头像', () => {
    expect(resolveAvatar('')).toBeNull()
    expect(resolveAvatar(null)).toBeNull()
    expect(resolveAvatar('alice/avatars/1.png')).toBeNull()
    expect(resolveAvatar('javascript:alert(1)')).toBeNull()
  })
})
