<script setup>
import { computed, onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import ShareCard from '@/views/share/ShareCard.vue'

/**
 * 分享列表：按天分段的时间流，负责分页加载（"加载更多"）与单条状态的就地更新。
 * fetcher(page, size) 需返回 Result：data = { list, total, hasMore }
 * focus（可选）：从通知跳转过来时要标出的分享，{ shareId, commentId }
 */
const props = defineProps({
  fetcher: { type: Function, required: true },
  showAuthor: { type: Boolean, default: true },
  pageSize: { type: Number, default: 20 },
  focus: { type: Object, default: null }
})

const emit = defineEmits(['edit', 'reaction'])

// 为了找到某条分享，最多向后翻这么多页
const MAX_SEARCH_PAGES = 10

const list = ref([])
const page = ref(0)
const total = ref(0)
const hasMore = ref(false)
const loading = ref(false)
const failed = ref(false)
let inflight = null

// 加载失败不算「空」：失败时要显示重试，而不是让人误以为还没有内容
const isEmpty = computed(() => !loading.value && !failed.value && list.value.length === 0)

const isTarget = (shareId) => !!props.focus && String(props.focus.shareId) === String(shareId)

// 把列表整理成"日期标记 + 条目"交替的结构，供模板按天分段渲染
const blocks = computed(() => {
  const out = []
  let lastDay = ''
  for (const item of list.value) {
    const label = dayLabel(item.createdAt)
    if (label !== lastDay) {
      out.push({ type: 'day', key: `day-${label}`, label })
      lastDay = label
    }
    out.push({ type: 'entry', key: item.id, item })
  }
  return out
})

function dayLabel(input) {
  const time = new Date(String(input || '').replace(' ', 'T'))
  if (Number.isNaN(time.getTime())) return ''
  const now = new Date()
  const startOfDay = (d) => new Date(d.getFullYear(), d.getMonth(), d.getDate()).getTime()
  const diffDays = Math.round((startOfDay(now) - startOfDay(time)) / 86400000)
  if (diffDays <= 0) return '今天'
  if (diffDays === 1) return '昨天'
  return `${time.getMonth() + 1} 月 ${time.getDate()} 日`
}

const load = (reset = false) => {
  if (loading.value) return inflight
  const nextPage = reset ? 1 : page.value + 1
  loading.value = true
  failed.value = false
  inflight = (async () => {
    try {
      const res = await props.fetcher(nextPage, props.pageSize)
      const data = res.data || {}
      const items = data.list || []
      list.value = reset ? items : list.value.concat(items)
      page.value = nextPage
      total.value = data.total || 0
      hasMore.value = !!data.hasMore
    } catch (e) {
      failed.value = true
    } finally {
      loading.value = false
    }
  })()
  return inflight
}

const reload = () => load(true)

/**
 * 保证某条分享已经在列表里（必要时继续向后翻页），返回是否找到。
 * 从通知跳转过来时用：那条分享可能不在第一页。
 */
const ensureLoaded = async (shareId) => {
  await inflight
  const found = () => list.value.some((item) => String(item.id) === String(shareId))
  for (let i = 0; i < MAX_SEARCH_PAGES && !found(); i++) {
    if (!hasMore.value || failed.value) break
    await load(false)
  }
  return found()
}

/** 发布成功后插到最前面（时间流按时间倒序） */
const prepend = (share) => {
  list.value.unshift(share)
  total.value += 1
}

const onReaction = (updated) => {
  const index = list.value.findIndex((item) => item.id === updated.id)
  if (index !== -1) list.value.splice(index, 1, updated)
  // 同时告诉父组件（收藏页需要知道"取消收藏"发生了）
  emit('reaction', updated)
}

const onDeleted = (id) => {
  remove(id)
}

/** 从列表里移除一条（删除分享后，或在收藏页取消收藏后） */
const remove = (id) => {
  const index = list.value.findIndex((item) => item.id === id)
  if (index !== -1) {
    list.value.splice(index, 1)
    total.value = Math.max(0, total.value - 1)
  }
}

onMounted(reload)

defineExpose({ reload, prepend, remove, list, total, ensureLoaded })
</script>

<template>
  <div class="forum-list">
    <div v-if="list.length > 0" class="forum-feed">
      <template v-for="block in blocks" :key="block.key">
        <p v-if="block.type === 'day'" class="forum-day">{{ block.label }}</p>
        <ShareCard
          v-else
          :share="block.item"
          :show-author="showAuthor"
          :focus="isTarget(block.item.id) ? focus : null"
          @reaction="onReaction"
          @deleted="onDeleted"
          @edit="emit('edit', $event)"
        />
      </template>

      <div v-if="failed" class="forum-more">
        <p class="forum-more__end">加载失败</p>
        <button class="forum-btn forum-btn--ghost" type="button" @click="load(false)">
          <el-icon><Refresh /></el-icon>重试
        </button>
      </div>
      <div v-else-if="hasMore" class="forum-more">
        <button class="forum-btn forum-btn--ghost" type="button" :disabled="loading" @click="load(false)">
          <el-icon v-if="loading"><Refresh /></el-icon>{{ loading ? '加载中' : '加载更多' }}
        </button>
      </div>
      <p v-else class="forum-more forum-more__end">已经到底了，共 {{ total }} 条</p>
    </div>

    <div v-else-if="isEmpty" class="forum-empty">
      <slot name="empty">
        <p class="forum-empty__title">还没有分享</p>
        <p class="forum-empty__text">点「分享链接」，或者直接在上面的输入框里写两句。</p>
      </slot>
    </div>

    <div v-else-if="failed" class="forum-more">
      <p class="forum-more__end">加载失败</p>
      <button class="forum-btn forum-btn--ghost" type="button" @click="load(true)">
        <el-icon><Refresh /></el-icon>重试
      </button>
    </div>
  </div>
</template>
