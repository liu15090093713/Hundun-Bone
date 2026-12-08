<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import defaultAvatar from '@/assets/img/common/user.jpg'
import { useUserStore } from '@/stores/user.js'
import { formatShareTime, resolveAvatar } from '@/utils/shareTime.js'
import {
  deleteShareAPI, favoriteShareAPI, likeShareAPI, unfavoriteShareAPI, unlikeShareAPI
} from '@/api/share.js'

const props = defineProps({
  share: { type: Object, required: true },
  // 作者页里不需要重复显示作者信息
  showAuthor: { type: Boolean, default: true }
})

// reaction：点赞/收藏后的最新状态；deleted：被删除的分享 id；edit：待编辑的分享
const emit = defineEmits(['reaction', 'deleted', 'edit'])

const router = useRouter()
const userStore = useUserStore()

const isAdmin = computed(() => Number(userStore.userInfo?.status) >= 2)
const isOwner = computed(() => String(userStore.userInfo?.id) === String(props.share.userId))
const canEdit = computed(() => isOwner.value)
const canDelete = computed(() => isOwner.value || isAdmin.value)
const avatarSrc = computed(() => resolveAvatar(props.share.author?.avatarUrl) || defaultAvatar)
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
    if (res.data?.favorited) ElMessage.success('已收藏')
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
  <article class="share-card">
    <header v-if="showAuthor" class="share-head">
      <div class="author" @click="goAuthor">
        <img class="avatar" :src="avatarSrc" alt="">
        <span class="name">{{ authorName }}</span>
      </div>
      <span class="time">
        {{ formatShareTime(share.createdAt) }}<template v-if="share.edited"> · 已编辑</template>
      </span>
    </header>

    <template v-if="share.type === 1">
      <a
        v-if="safeUrl"
        class="link-title"
        :href="safeUrl"
        target="_blank"
        rel="noopener noreferrer nofollow"
      >{{ share.title || share.url }}<el-icon><Link /></el-icon></a>
      <span v-else class="link-title">{{ share.title || share.url }}</span>
      <div v-if="host" class="link-host">{{ host }}</div>
      <p v-if="share.summary" class="summary">{{ share.summary }}</p>
    </template>

    <p class="content" :class="{ 'text-body': share.type !== 1 }">{{ share.content }}</p>

    <footer class="share-foot">
      <button
        class="act"
        :class="{ active: share.liked }"
        :disabled="busy"
        type="button"
        aria-label="点赞"
        @click="toggleLike"
      >
        <el-icon><Pointer /></el-icon><span>{{ share.likeCount || 0 }}</span>
      </button>
      <button
        class="act"
        :class="{ active: share.favorited }"
        :disabled="busy"
        type="button"
        @click="toggleFavorite"
      >
        <el-icon><component :is="share.favorited ? 'StarFilled' : 'Star'" /></el-icon>
        <span>{{ share.favorited ? '已收藏' : '收藏' }}</span>
      </button>
      <span class="spacer"></span>
      <button v-if="canEdit" class="act muted" type="button" @click="emit('edit', share)">
        <el-icon><Edit /></el-icon><span>编辑</span>
      </button>
      <button v-if="canDelete" class="act muted danger" type="button" @click="confirmDelete">
        <el-icon><Delete /></el-icon><span>删除</span>
      </button>
    </footer>
  </article>
</template>

<style scoped lang="less">
.share-card {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 18px 20px;
  background: #fff;
  border: 1px solid rgba(195, 39, 43, 0.06);
  border-radius: 16px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.06);
}
.share-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}
.author {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  cursor: pointer;
  .avatar {
    width: 32px;
    height: 32px;
    border-radius: 50%;
    object-fit: cover;
    flex-shrink: 0;
  }
  .name {
    font-weight: 600;
    color: #333;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
  &:hover .name {
    color: #C3272B;
  }
}
.time {
  flex-shrink: 0;
  font-size: 12px;
  color: #999;
}
.link-title {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  font-size: 17px;
  font-weight: 700;
  line-height: 1.45;
  color: #1f2329;
  word-break: break-all;
  .el-icon {
    flex-shrink: 0;
    margin-top: 4px;
    color: #C3272B;
  }
  &:hover {
    color: #C3272B;
  }
}
.link-host {
  margin-top: -6px;
  font-size: 12px;
  color: #999;
}
.summary {
  font-size: 14px;
  line-height: 1.6;
  color: #666;
  display: -webkit-box;
  -webkit-line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.content {
  font-size: 15px;
  line-height: 1.7;
  color: #333;
  white-space: pre-wrap;
  word-break: break-word;
}
.text-body {
  padding: 12px 14px;
  background: #FFF8E8;
  border-radius: 12px;
}
.share-foot {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 2px;
  padding-top: 10px;
  border-top: 1px dashed #f0e6d6;
}
.spacer {
  flex: 1;
}
.act {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 10px;
  border-radius: 999px;
  font-size: 13px;
  color: #666;
  cursor: pointer;
  transition: background-color 0.2s, color 0.2s;
  .el-icon {
    font-size: 16px;
  }
  span {
    line-height: 1;
  }
  &:hover:not(:disabled) {
    background: #FFF3E0;
    color: #C3272B;
  }
  &.active {
    color: #C3272B;
    font-weight: 600;
  }
  &.muted {
    font-size: 12px;
    color: #999;
  }
  &.danger:hover {
    background: #FDECEC;
    color: #C3272B;
  }
  &:disabled {
    cursor: not-allowed;
    opacity: 0.6;
  }
}
@media (max-width: 600px) {
  .share-card {
    padding: 14px 14px;
  }
  .link-title {
    font-size: 16px;
  }
}
</style>
