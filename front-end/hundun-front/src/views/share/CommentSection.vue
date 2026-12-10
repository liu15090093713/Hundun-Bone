<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user.js'
import { formatShareTime } from '@/utils/shareTime.js'
import {
  deleteCommentAPI, getCommentsAPI, publishCommentAPI, updateCommentAPI
} from '@/api/share.js'

/**
 * 某条分享下的评论区。默认收起，由父组件通过 v-model:open 控制展开；
 * 第一次展开时才去加载评论。
 * 两层结构：一级评论 + 对一级评论的回复（不能回复回复）。
 */
const props = defineProps({
  shareId: { type: Number, required: true },
  open: { type: Boolean, default: false },
  // 从通知跳转过来时要标出的评论 ID；不需要时为 null
  focusCommentId: { type: Number, default: null }
})
// count-change：评论数发生变化（新增 +1，删除 -1），父组件用它更新"评论 N"按钮
const emit = defineEmits(['count-change'])

const COMMENT_MAX = 500

const rootRef = ref(null)

const userStore = useUserStore()
const tree = ref([])
const total = ref(0)
const loading = ref(false)
const failed = ref(false)

const draft = ref('')
const replyingTo = ref(null) // 被回复的一级评论
const posting = ref(false)
const textareaRef = ref(null)

const editingId = ref(null)
const editingText = ref('')
const savingId = ref(null)

const isAdmin = computed(() => Number(userStore.userInfo?.status) >= 2)
const canPublish = computed(() => draft.value.trim().length > 0 && !posting.value)
const placeholder = computed(() => (replyingTo.value ? `回复 ${nameOf(replyingTo.value.author)}…` : '写下你的评论'))

const nameOf = (author) => author?.nickname || author?.username || '匿名'

const load = async () => {
  loading.value = true
  failed.value = false
  try {
    const res = await getCommentsAPI(props.shareId)
    tree.value = res.data || []
    total.value = tree.value[0]?.total ?? 0
  } catch (e) {
    failed.value = true
  } finally {
    loading.value = false
  }
}

// 组件通常在展开时才被创建（父组件用 v-if），所以挂载时如果已经是展开状态，要立即加载
watch(() => props.open, async (open) => {
  if (!open) return
  if (tree.value.length === 0 && !failed.value) await load()
  await nextTick()
  textareaRef.value?.focus()
  // 从通知跳过来时，滚到对应的那条评论
  if (props.focusCommentId) {
    const target = rootRef.value?.querySelector?.(`[data-comment-id="${props.focusCommentId}"]`)
    target?.scrollIntoView?.({ block: 'center' })
  }
}, { immediate: true })

const replaceComment = (updated) => {
  for (const top of tree.value) {
    if (top.id === updated.id) {
      Object.assign(top, updated, { replies: top.replies })
      return
    }
    const index = top.replies.findIndex((r) => r.id === updated.id)
    if (index !== -1) {
      top.replies.splice(index, 1, updated)
      return
    }
  }
}

const publish = async () => {
  if (!canPublish.value) return
  posting.value = true
  try {
    const res = await publishCommentAPI(props.shareId, draft.value.trim(), replyingTo.value?.id ?? null)
    const created = res.data
    draft.value = ''
    if (created.parentId) {
      // 新回复归到对应的一级评论下面
      const parent = tree.value.find((c) => c.id === created.parentId)
      parent?.replies.push(created)
    } else {
      tree.value.push(created)
    }
    total.value += 1
    emit('count-change', 1)
    replyingTo.value = null
  } catch (e) {
    // 错误提示（含新用户冷静期）由请求拦截器统一处理，保留已输入内容
  } finally {
    posting.value = false
  }
}

const startReply = async (comment) => {
  replyingTo.value = comment
  await nextTick()
  textareaRef.value?.focus()
}

const startEdit = (comment) => {
  editingId.value = comment.id
  editingText.value = comment.content
}

const cancelEdit = () => {
  editingId.value = null
  editingText.value = ''
}

const saveEdit = async (comment) => {
  const content = editingText.value.trim()
  if (!content || content.length > COMMENT_MAX || savingId.value) return
  savingId.value = comment.id
  try {
    const res = await updateCommentAPI(props.shareId, comment.id, content)
    replaceComment(res.data)
    cancelEdit()
    ElMessage.success('已保存修改')
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    savingId.value = null
  }
}

const confirmDelete = async (comment) => {
  const own = isMine(comment)
  try {
    await ElMessageBox.confirm(
      own ? '删除后这条评论将不再显示。' : `确定删除 ${nameOf(comment.author)} 的这条评论吗？`,
      '删除评论',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消', confirmButtonClass: 'el-button--danger' }
    )
  } catch (e) {
    return
  }
  try {
    await deleteCommentAPI(props.shareId, comment.id)
    total.value = Math.max(0, total.value - 1)
    emit('count-change', -1)
    if (comment.parentId) {
      const parent = tree.value.find((c) => c.id === comment.parentId)
      const index = parent?.replies.findIndex((r) => r.id === comment.id) ?? -1
      if (index !== -1) parent.replies.splice(index, 1)
    } else if (comment.replies.length === 0) {
      const index = tree.value.findIndex((c) => c.id === comment.id)
      if (index !== -1) tree.value.splice(index, 1)
    } else {
      // 下面还有回复：保留一行"评论已删除"占位
      comment.deleted = true
      comment.content = ''
    }
    ElMessage.success('已删除')
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  }
}

const isMine = (comment) => String(userStore.userInfo?.id) === String(comment.userId)
const canDelete = (comment) => isMine(comment) || isAdmin.value
</script>

<template>
  <section v-if="open" ref="rootRef" class="forum-comments" aria-label="评论">
    <p v-if="loading" class="forum-comments__state">正在加载评论</p>

    <div v-else-if="failed" class="forum-comments__state">
      评论加载失败
      <button type="button" class="forum-act" @click="load">重试</button>
    </div>

    <template v-else>
      <ul v-if="tree.length > 0" class="forum-comment-list">
        <li
          v-for="comment in tree"
          :key="comment.id"
          class="forum-comment"
          :class="{ 'forum-comment--target': comment.id === focusCommentId }"
          :data-comment-id="comment.id"
        >
          <div class="forum-comment__meta">
            <span class="forum-comment__author">{{ nameOf(comment.author) }}</span>
            <span class="forum-entry__time">{{ formatShareTime(comment.createdAt) }}</span>
            <span v-if="comment.edited" class="forum-entry__time">已编辑</span>
          </div>

          <p v-if="comment.deleted" class="forum-comment__text forum-comment__text--deleted">评论已删除</p>

          <template v-else>
            <p v-if="editingId !== comment.id" class="forum-comment__text">{{ comment.content }}</p>
            <form v-else class="forum-comment__edit" @submit.prevent="saveEdit(comment)">
              <label class="forum-visually-hidden" :for="`edit-${comment.id}`">修改评论</label>
              <textarea
                :id="`edit-${comment.id}`"
                v-model="editingText"
                :maxlength="COMMENT_MAX"
                rows="3"
              ></textarea>
              <div class="forum-comment__edit-actions">
                <button type="button" class="forum-act" @click="cancelEdit">取消</button>
                <button type="submit" class="forum-act forum-act--save" :disabled="!editingText.trim() || savingId">
                  {{ savingId ? '保存中' : '保存' }}
                </button>
              </div>
            </form>

            <div class="forum-comment__actions">
              <button type="button" class="forum-act" @click="startReply(comment)">回复</button>
              <button v-if="isMine(comment)" type="button" class="forum-act" @click="startEdit(comment)">编辑</button>
              <button v-if="canDelete(comment)" type="button" class="forum-act forum-act--danger" @click="confirmDelete(comment)">
                删除
              </button>
            </div>
          </template>

          <ul v-if="comment.replies.length > 0" class="forum-comment-list forum-comment-list--replies">
            <li
              v-for="reply in comment.replies"
              :key="reply.id"
              class="forum-comment"
              :class="{ 'forum-comment--target': reply.id === focusCommentId }"
              :data-comment-id="reply.id"
            >
              <div class="forum-comment__meta">
                <span class="forum-comment__author">{{ nameOf(reply.author) }}</span>
                <span v-if="reply.replyToName" class="forum-comment__to">回复 {{ reply.replyToName }}</span>
                <span class="forum-entry__time">{{ formatShareTime(reply.createdAt) }}</span>
                <span v-if="reply.edited" class="forum-entry__time">已编辑</span>
              </div>
              <p class="forum-comment__text">{{ reply.content }}</p>
              <div class="forum-comment__actions">
                <button v-if="isMine(reply)" type="button" class="forum-act" @click="startEdit(reply)">编辑</button>
                <button v-if="canDelete(reply)" type="button" class="forum-act forum-act--danger" @click="confirmDelete(reply)">
                  删除
                </button>
              </div>
            </li>
          </ul>
        </li>
      </ul>
      <p v-else class="forum-comments__state">还没有评论，来说两句</p>

      <form class="forum-comment-form" @submit.prevent="publish">
        <label class="forum-visually-hidden" :for="`comment-${shareId}`">{{ replyingTo ? '回复评论' : '写评论' }}</label>
        <textarea
          :id="`comment-${shareId}`"
          ref="textareaRef"
          v-model="draft"
          :maxlength="COMMENT_MAX"
          rows="2"
          :placeholder="placeholder"
          @keydown.enter.meta.prevent="publish"
          @keydown.enter.ctrl.prevent="publish"
        ></textarea>
        <div class="forum-comment-form__row">
          <button v-if="replyingTo" type="button" class="forum-comment-form__target" @click="replyingTo = null">
            正在回复 {{ nameOf(replyingTo.author) }}，点这里取消
          </button>
          <button type="submit" class="forum-btn forum-btn--primary" :disabled="!canPublish">
            {{ posting ? '发布中' : (replyingTo ? '回复' : '评论') }}
          </button>
        </div>
      </form>
    </template>
  </section>
</template>
