<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Check, Refresh } from '@element-plus/icons-vue'
import {
  getNotificationsAPI, markAllNotificationsReadAPI, markNotificationReadAPI
} from '@/api/notification.js'
import { useNotificationStore } from '@/stores/notification.js'
import { formatShareTime } from '@/utils/shareTime.js'
import ForumShell from '@/views/share/ForumShell.vue'

/**
 * 通知页：别人赞了你的分享、评论了你的分享、回复了你的评论，混在一个列表里按时间倒序。
 * 点开一条会跳到对应的分享（评论类通知会展开并定位到那条评论），同时把这条标为已读。
 */
const PAGE_SIZE = 20

// 句式：「谁」 + 动作 + 「分享标题」
const VERB = {
  1: '赞了你的分享',
  2: '评论了你的分享',
  3: '回复了你在下面这条分享里的评论'
}

const router = useRouter()
const notificationStore = useNotificationStore()

const list = ref([])
const page = ref(0)
const total = ref(0)
const hasMore = ref(false)
const loading = ref(false)
const failed = ref(false)
const markingAll = ref(false)

const unread = computed(() => list.value.filter((item) => !item.isRead).length)
const subtitle = computed(() => {
  if (total.value === 0) return ''
  return unread.value > 0 ? `${unread.value} 条未读` : `共 ${total.value} 条，没有未读`
})

const nameOf = (item) => item.actor?.nickname || item.actor?.username || '匿名'
const verb = (item) => VERB[item.type] || '与你互动'

const load = async (reset = false) => {
  if (loading.value) return
  const nextPage = reset ? 1 : page.value + 1
  loading.value = true
  failed.value = false
  try {
    const res = await getNotificationsAPI(nextPage, PAGE_SIZE)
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

const open = (item) => {
  if (!item.isRead) {
    // 先在页面上标为已读，再通知后端；后端失败时铃铛的数字会在下一次刷新时改回来
    item.isRead = true
    notificationStore.setUnread(notificationStore.unread - 1)
    markNotificationReadAPI(item.id).catch(() => {}).finally(() => notificationStore.refresh())
  }
  const query = { share: item.shareId }
  if (item.commentId) query.comment = item.commentId
  router.push({ path: '/user/feed', query })
}

const markAll = async () => {
  if (markingAll.value || unread.value === 0) return
  markingAll.value = true
  try {
    await markAllNotificationsReadAPI()
    list.value.forEach((item) => { item.isRead = true })
    notificationStore.setUnread(0)
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    markingAll.value = false
  }
}

onMounted(() => {
  load(true)
  // 从别的页面回到这里时，铃铛上的数字也顺便刷新一次
  notificationStore.refresh()
})
</script>

<template>
  <ForumShell title="通知" :subtitle="subtitle" back-to="/user/feed">
    <div class="forum-notice">
      <template v-if="list.length > 0">
        <div class="forum-notice__bar">
          <p class="forum-notice__hint">点开一条通知会跳到对应的分享，并把它标为已读。</p>
          <button
            v-if="unread > 0"
            class="forum-btn forum-btn--ghost"
            type="button"
            :disabled="markingAll"
            @click="markAll"
          >
            <el-icon><Check /></el-icon>{{ markingAll ? '处理中' : '全部标为已读' }}
          </button>
        </div>

        <ul class="forum-notice__list">
          <li v-for="item in list" :key="item.id">
            <button
              class="forum-notice__item"
              :class="{ 'forum-notice__item--unread': !item.isRead }"
              type="button"
              @click="open(item)"
            >
              <span class="forum-notice__dot" aria-hidden="true"></span>
              <span class="forum-notice__body">
                <span class="forum-notice__text">
                  <span v-if="!item.isRead" class="forum-visually-hidden">未读：</span>
                  <b>{{ nameOf(item) }}</b>
                  {{ verb(item) }}
                  <span class="forum-notice__target">「{{ item.shareTitle }}」</span>
                </span>
                <span v-if="item.excerpt" class="forum-notice__excerpt">{{ item.excerpt }}</span>
              </span>
              <span class="forum-notice__time">{{ formatShareTime(item.createdAt) }}</span>
            </button>
          </li>
        </ul>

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
      </template>

      <div v-else-if="failed" class="forum-more">
        <p class="forum-more__end">加载失败</p>
        <button class="forum-btn forum-btn--ghost" type="button" @click="load(true)">
          <el-icon><Refresh /></el-icon>重试
        </button>
      </div>

      <p v-else-if="loading" class="forum-more forum-more__end">正在加载</p>

      <div v-else class="forum-empty">
        <p class="forum-empty__title">还没有通知</p>
        <p class="forum-empty__text">有人赞了你的分享、评论了你或回复了你，都会出现在这里。</p>
      </div>
    </div>
  </ForumShell>
</template>
