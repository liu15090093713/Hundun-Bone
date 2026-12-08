<script setup>
import { computed, onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import ShareCard from '@/views/share/ShareCard.vue'

/**
 * 分享列表：负责分页加载（"加载更多"）与单条状态的就地更新。
 * fetcher(page, size) 需返回 Result：data = { list, total, hasMore }
 */
const props = defineProps({
  fetcher: { type: Function, required: true },
  showAuthor: { type: Boolean, default: true },
  emptyText: { type: String, default: '还没有分享' },
  pageSize: { type: Number, default: 20 }
})

const emit = defineEmits(['edit'])

const list = ref([])
const page = ref(0)
const total = ref(0)
const hasMore = ref(false)
const loading = ref(false)
const failed = ref(false)

const isEmpty = computed(() => !loading.value && list.value.length === 0)

const load = async (reset = false) => {
  if (loading.value) return
  const nextPage = reset ? 1 : page.value + 1
  loading.value = true
    failed.value = false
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
}

const reload = () => load(true)

/** 发布成功后插到最前面（时间流按时间倒序） */
const prepend = (share) => {
  list.value.unshift(share)
  total.value += 1
}

const onReaction = (updated) => {
  const index = list.value.findIndex((item) => item.id === updated.id)
  if (index !== -1) list.value.splice(index, 1, updated)
}

const onDeleted = (id) => {
  const index = list.value.findIndex((item) => item.id === id)
  if (index !== -1) {
    list.value.splice(index, 1)
    total.value = Math.max(0, total.value - 1)
  }
}

onMounted(reload)

defineExpose({ reload, prepend, list })
</script>

<template>
  <div class="share-list">
    <slot name="toolbar" :reload="reload"></slot>

    <transition-group name="list" tag="div" class="cards">
      <ShareCard
        v-for="item in list"
        :key="item.id"
        :share="item"
        :show-author="showAuthor"
        @reaction="onReaction"
        @deleted="onDeleted"
        @edit="emit('edit', $event)"
      />
    </transition-group>

    <div v-if="isEmpty" class="empty">
      <slot name="empty">
        <p class="empty-text">{{ emptyText }}</p>
      </slot>
    </div>

    <div v-if="failed" class="more">
      <p class="hint">加载失败</p>
      <button class="more-btn" type="button" @click="load(list.length === 0)">
        <el-icon><Refresh /></el-icon>重试
      </button>
    </div>
    <div v-else-if="hasMore" class="more">
      <button class="more-btn" type="button" :disabled="loading" @click="load(false)">
        <el-icon v-if="loading" class="is-loading"><Refresh /></el-icon>
        {{ loading ? '加载中…' : '加载更多' }}
      </button>
    </div>
    <p v-else-if="list.length > 0" class="hint end">已经到底啦，共 {{ total }} 条</p>
  </div>
</template>

<style scoped lang="less">
.share-list {
  width: 100%;
}
.cards {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.empty {
  padding: 60px 20px;
  text-align: center;
  background: #fff;
  border-radius: 16px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  .empty-text {
    font-size: 15px;
    color: #999;
  }
}
.more {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 18px 0 6px;
}
.more-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 8px 22px;
  border-radius: 999px;
  font-size: 14px;
  color: #C3272B;
  background: #fff;
  border: 1px solid #f0d9d9;
  cursor: pointer;
  transition: all 0.2s;
  &:hover:not(:disabled) {
    background: #C3272B;
    color: #fff;
  }
  &:disabled {
    cursor: not-allowed;
    opacity: 0.6;
  }
}
.hint {
  font-size: 12px;
  color: #999;
  &.end {
    text-align: center;
    padding: 14px 0 0;
  }
}
.list-enter-active,
.list-leave-active {
  transition: all 0.3s ease;
}
.list-enter-from,
.list-leave-to {
  opacity: 0;
  transform: translateY(10px);
}
.list-leave-active {
  position: absolute;
  width: 100%;
}
.list-move {
  transition: transform 0.3s ease;
}
</style>
