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
</script>

<template>
  <ForumShell title="我的收藏" :subtitle="subtitle" back-to="/user/feed">
    <ShareList ref="listRef" :fetcher="getFavoritesAPI">
      <template #empty>
        <p class="forum-empty__title">还没有收藏</p>
        <p class="forum-empty__text">在分享广场看到好东西，点「收藏」就能存到这里。</p>
      </template>
    </ShareList>
  </ForumShell>
</template>
