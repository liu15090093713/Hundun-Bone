<script setup>
import { computed, ref } from 'vue'
import { getFavoritesAPI } from '@/api/share.js'
import ForumShell from '@/views/share/ForumShell.vue'
import ShareList from '@/views/share/ShareList.vue'

/**
 * 我的收藏：按收藏时间倒序
 */
const listRef = ref(null)
const subtitle = computed(() => {
  const total = listRef.value?.total || 0
  return total > 0 ? `共 ${total} 条，按收藏时间排列` : ''
})

// 在收藏页里取消收藏后，这条就不该再出现在列表里
const onReaction = (updated) => {
  if (!updated.favorited) listRef.value?.remove(updated.id)
}
</script>

<template>
  <ForumShell title="我的收藏" :subtitle="subtitle" back-to="/user/feed">
    <ShareList ref="listRef" :fetcher="getFavoritesAPI" @reaction="onReaction">
      <template #empty>
        <p class="forum-empty__title">还没有收藏</p>
        <p class="forum-empty__text">在分享广场看到好东西，点「收藏」就能存到这里。</p>
      </template>
    </ShareList>
  </ForumShell>
</template>
