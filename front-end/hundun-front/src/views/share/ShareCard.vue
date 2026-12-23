<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user.js'
import { formatShareTime } from '@/utils/shareTime.js'
import CommentSection from '@/views/share/CommentSection.vue'
import {
  deleteShareAPI, favoriteShareAPI, likeShareAPI, unfavoriteShareAPI, unlikeShareAPI
} from '@/api/share.js'

const props = defineProps({
  share: { type: Object, required: true },
  // 作者页里不需要重复显示作者信息
  showAuthor: { type: Boolean, default: true },
  // 从通知跳转过来时要标出这条分享：{ shareId, commentId }。传入时评论区直接展开
  focus: { type: Object, default: null }
})

// reaction：点赞/收藏后的最新状态；deleted：被删除的分享 id；edit：待编辑的分享
const emit = defineEmits(['reaction', 'deleted', 'edit'])

const router = useRouter()
const userStore = useUserStore()

const isAdmin = computed(() => Number(userStore.userInfo?.status) >= 2)
const isOwner = computed(() => String(userStore.userInfo?.id) === String(props.share.userId))
const canEdit = computed(() => isOwner.value)
const canDelete = computed(() => isOwner.value || isAdmin.value)
const isLink = computed(() => props.share.type === 1)
const authorName = computed(() => props.share.author?.nickname || props.share.author?.username || '匿名')
// 只有 http/https 才渲染成可点击链接
const safeUrl = computed(() => (/^https?:\/\//i.test(props.share.url || '') ? props.share.url : null))
const host = computed(() => {
  try {
    return safeUrl.value ? new URL(safeUrl.value).hostname : ''
  } catch (e) {
    return ''
  }
})

const busy = ref(false)

// 图片 / 视频。旧分享没有 media 字段，按空列表处理
const mediaList = computed(() => (Array.isArray(props.share.media) ? props.share.media : []))
const images = computed(() => mediaList.value.filter((m) => Number(m.type) === 1))
const video = computed(() => mediaList.value.find((m) => Number(m.type) === 2) || null)

// 大图预览：点击图片打开，支持左右切换，ESC 或点遮罩关闭
const viewerOpen = ref(false)
const viewerIndex = ref(0)
const viewerImage = computed(() => images.value[viewerIndex.value] || null)
const openViewer = (index) => {
  if (!images.value.length) return
  viewerIndex.value = Math.min(Math.max(index, 0), images.value.length - 1)
  viewerOpen.value = true
}
const closeViewer = () => {
  viewerOpen.value = false
}
const stepViewer = (delta) => {
  const total = images.value.length
  if (total <= 1) return
  viewerIndex.value = (viewerIndex.value + delta + total) % total
}
const onViewerKeydown = (event) => {
  if (!viewerOpen.value) return
  if (event.key === 'Escape') closeViewer()
  else if (event.key === 'ArrowLeft') stepViewer(-1)
  else if (event.key === 'ArrowRight') stepViewer(1)
}
watch(viewerOpen, (open) => {
  if (typeof document === 'undefined') return
  if (open) document.addEventListener('keydown', onViewerKeydown)
  else document.removeEventListener('keydown', onViewerKeydown)
})
watch(images, (list) => {
  if (!list.length) {
    viewerOpen.value = false
  } else if (viewerIndex.value >= list.length) {
    viewerIndex.value = list.length - 1
  }
})
onBeforeUnmount(() => {
  if (typeof document !== 'undefined') document.removeEventListener('keydown', onViewerKeydown)
})

// 评论区默认收起；评论数先取列表里的数字，有增减时在本地更新
// 从通知跳过来（focus）时例外：直接展开，方便定位到那条评论
const commentsOpen = ref(!!props.focus)
// focus 通常是列表加载完才传进来的，所以要盯着它：一旦被指定，就展开评论区
watch(() => props.focus, (value) => {
  if (value) commentsOpen.value = true
})
const commentCount = ref(props.share.commentCount || 0)
watch(() => props.share.commentCount, (value) => { commentCount.value = value || 0 })

const goAuthor = () => {
  if (!props.share.author?.id) return
  router.push(`/user/shares/${props.share.author.id}`)
}

const applyReaction = (data) => {
  emit('reaction', {
    ...props.share,
    liked: !!data?.liked,
    favorited: !!data?.favorited,
    likeCount: data?.likeCount ?? props.share.likeCount
  })
}

const toggleLike = async () => {
  if (busy.value) return
  busy.value = true
  try {
    const res = props.share.liked
      ? await unlikeShareAPI(props.share.id)
      : await likeShareAPI(props.share.id)
    applyReaction(res.data)
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    busy.value = false
  }
}

const toggleFavorite = async () => {
  if (busy.value) return
  busy.value = true
  try {
    const res = props.share.favorited
      ? await unfavoriteShareAPI(props.share.id)
      : await favoriteShareAPI(props.share.id)
    applyReaction(res.data)
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    busy.value = false
  }
}

const confirmDelete = async () => {
  const tip = isOwner.value
    ? '删除后这条分享将不再显示，管理员仍可恢复。'
    : `确定删除 ${authorName.value} 的这条分享吗？`
  try {
    await ElMessageBox.confirm(tip, '删除分享', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      confirmButtonClass: 'el-button--danger'
    })
  } catch (e) {
    return
  }
  try {
    await deleteShareAPI(props.share.id)
    ElMessage.success('已删除')
    emit('deleted', props.share.id)
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  }
}
</script>

<template>
  <article
    :id="`share-${share.id}`"
    class="forum-entry"
    :class="{ 'forum-entry--target': !!focus }"
  >
    <div class="forum-entry__meta">
      <button v-if="showAuthor" class="forum-entry__author" type="button" @click="goAuthor">
        {{ authorName }}
      </button>
      <span class="forum-entry__time">{{ formatShareTime(share.createdAt) }}</span>
      <span v-if="share.edited" class="forum-entry__time">已编辑</span>
    </div>

    <template v-if="isLink">
      <a
        v-if="safeUrl"
        class="forum-entry__title"
        :href="safeUrl"
        target="_blank"
        rel="noopener noreferrer nofollow"
      >{{ share.title || share.url }}</a>
      <span v-else class="forum-entry__title">{{ share.title || share.url }}</span>
      <span v-if="host" class="forum-entry__host">{{ host }}</span>
      <p v-if="share.summary" class="forum-entry__note">{{ share.summary }}</p>
      <p v-if="share.content" class="forum-entry__text">{{ share.content }}</p>
    </template>

    <p v-else-if="share.content" class="forum-entry__text">{{ share.content }}</p>

    <div
      v-if="images.length"
      class="forum-media"
      :class="{ 'forum-media--single': images.length === 1 }"
      :style="{ '--media-cols': String(Math.min(images.length, 3)) }"
    >
      <button
        v-for="(item, index) in images"
        :key="item.token"
        class="forum-media__item"
        type="button"
        :aria-label="`查看第 ${index + 1} 张图片，共 ${images.length} 张`"
        @click="openViewer(index)"
      >
        <img :src="item.url" :alt="`分享图片 ${index + 1}`" loading="lazy" />
      </button>
    </div>

    <div v-else-if="video" class="forum-media forum-media--video">
      <video :src="video.url" controls preload="metadata" playsinline></video>
    </div>

    <div class="forum-entry__actions">
      <button
        class="forum-act"
        type="button"
        :aria-pressed="share.liked ? 'true' : 'false'"
        :disabled="busy"
        @click="toggleLike"
      >
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M7 11v9M7 11l3.5-7a2 2 0 0 1 3.8 1.2L13.6 9H19a2 2 0 0 1 2 2.4l-1.4 6.8A3 3 0 0 1 16.7 20H7"/></svg>
        <span>{{ share.liked ? '已赞' : '赞' }}</span>
        <span class="forum-entry__count">{{ share.likeCount || 0 }}</span>
      </button>
      <button
        class="forum-act"
        type="button"
        :aria-pressed="share.favorited ? 'true' : 'false'"
        :disabled="busy"
        @click="toggleFavorite"
      >
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" aria-hidden="true"><path d="M12 3.5l2.6 5.3 5.9.9-4.3 4.1 1 5.8L12 16.9l-5.2 2.7 1-5.8-4.3-4.1 5.9-.9z"/></svg>
        <span>{{ share.favorited ? '已收藏' : '收藏' }}</span>
      </button>
      <button
        class="forum-act"
        type="button"
        :aria-expanded="commentsOpen ? 'true' : 'false'"
        @click="commentsOpen = !commentsOpen"
      >
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M20 15a3 3 0 0 1-3 3H8l-4 4V6a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3z"/></svg>
        <span>{{ commentsOpen ? '收起评论' : '评论' }}</span>
        <span class="forum-entry__count">{{ commentCount }}</span>
      </button>
      <span class="spacer"></span>
      <button v-if="canEdit" class="forum-act" type="button" @click="emit('edit', share)">编辑</button>
      <button v-if="canDelete" class="forum-act forum-act--danger" type="button" @click="confirmDelete">
        删除
      </button>
    </div>

    <CommentSection
      v-if="commentsOpen"
      v-model:open="commentsOpen"
      :share-id="share.id"
      :focus-comment-id="focus?.commentId || null"
      @count-change="commentCount += $event"
    />

    <div
      v-if="viewerOpen && viewerImage"
      class="forum-viewer"
      role="dialog"
      aria-modal="true"
      aria-label="图片预览"
      @click.self="closeViewer"
    >
      <button class="forum-viewer__close" type="button" aria-label="关闭预览" @click="closeViewer">×</button>
      <button
        v-if="images.length > 1"
        class="forum-viewer__nav forum-viewer__nav--prev"
        type="button"
        aria-label="上一张"
        @click="stepViewer(-1)"
      >‹</button>
      <img class="forum-viewer__image" :src="viewerImage.url" :alt="`分享图片 ${viewerIndex + 1}`" />
      <button
        v-if="images.length > 1"
        class="forum-viewer__nav forum-viewer__nav--next"
        type="button"
        aria-label="下一张"
        @click="stepViewer(1)"
      >›</button>
      <span v-if="images.length > 1" class="forum-viewer__count">{{ viewerIndex + 1 }} / {{ images.length }}</span>
    </div>
  </article>
</template>
