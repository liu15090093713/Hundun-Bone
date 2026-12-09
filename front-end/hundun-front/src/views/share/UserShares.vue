<script setup>
import { computed, ref } from 'vue'
import { useRoute } from 'vue-router'
import { useUserStore } from '@/stores/user.js'
import { getUserSharesAPI } from '@/api/share.js'
import ForumShell from '@/views/share/ForumShell.vue'
import ShareList from '@/views/share/ShareList.vue'
import ShareComposer from '@/views/share/ShareComposer.vue'
import SharePublishDialog from '@/views/share/SharePublishDialog.vue'

/**
 * 某个用户的分享页（"我的分享"和"TA 的分享"共用）
 */
const route = useRoute()
const userStore = useUserStore()

const listRef = ref(null)
const dialogVisible = ref(false)
const editingShare = ref(null)

const userId = computed(() => Number(route.params.userId))
const isMe = computed(() => String(userStore.userInfo?.id) === String(userId.value))

// 别人的名字取自列表里第一条分享的作者信息，避免再多一次用户信息请求
const pageTitle = computed(() => {
  if (isMe.value) return '我的分享'
  const author = listRef.value?.list?.[0]?.author
  const name = author?.nickname || author?.username
  return name ? `${name} 的分享` : 'TA 的分享'
})

const subtitle = computed(() => {
  const total = listRef.value?.total || 0
  return total > 0 ? `共 ${total} 条` : ''
})

const openComposeLink = () => {
  editingShare.value = null
  dialogVisible.value = true
}

const openEdit = (share) => {
  editingShare.value = share
  dialogVisible.value = true
}
</script>

<template>
  <ForumShell :title="pageTitle" :subtitle="subtitle" back-to="/user/feed">
    <template v-if="isMe" #aside>
      <router-link class="forum-side-link" to="/user/favorites">
        <span>我的收藏</span>
      </router-link>
    </template>

    <!-- 只有在自己的页面里才能发布 -->
    <ShareComposer v-if="isMe" @published="listRef?.prepend($event)" @compose-link="openComposeLink" />

    <ShareList
      ref="listRef"
      :key="userId"
      :fetcher="(page, size) => getUserSharesAPI(userId, page, size)"
      :show-author="false"
      @edit="openEdit"
    >
      <template #empty>
        <template v-if="isMe">
          <p class="forum-empty__title">你还没有分享过</p>
          <p class="forum-empty__text">在分享广场看到好的链接，顺手分享出来吧。</p>
        </template>
        <template v-else>
          <p class="forum-empty__title">还没有分享</p>
        </template>
      </template>
    </ShareList>
  </ForumShell>

  <SharePublishDialog
    v-model="dialogVisible"
    :share="editingShare"
    @saved="editingShare ? listRef?.reload() : listRef?.prepend($event)"
  />
</template>
