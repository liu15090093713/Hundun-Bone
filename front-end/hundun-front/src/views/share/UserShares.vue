<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user.js'
import { getUserSharesAPI } from '@/api/share.js'
import ShareList from '@/views/share/ShareList.vue'
import SharePublishDialog from '@/views/share/SharePublishDialog.vue'

/**
 * 某个用户的分享页（"我的分享"和"TA 的分享"共用）
 */
const route = useRoute()
const router = useRouter()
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

const openCompose = () => {
  editingShare.value = null
  dialogVisible.value = true
}

const openEdit = (share) => {
  editingShare.value = share
  dialogVisible.value = true
}

const back = () => {
  router.push('/user/feed')
}
</script>

<template>
  <div class="user-shares">
    <div class="user-shares-inner">
      <header class="page-head">
        <button class="back" type="button" aria-label="返回时间流" @click="back">
          <el-icon><ArrowLeft /></el-icon>返回
        </button>
        <h1>{{ pageTitle }}</h1>
      </header>

      <ShareList
        ref="listRef"
        :key="userId"
        :fetcher="(page, size) => getUserSharesAPI(userId, page, size)"
        :show-author="false"
        :empty-text="isMe ? '你还没有分享过，来发第一条吧' : 'TA 还没有分享过'"
        @edit="openEdit"
      >
        <template v-if="isMe" #toolbar>
          <div class="toolbar">
            <el-button type="primary" round @click="openCompose">分享</el-button>
          </div>
        </template>
      </ShareList>
    </div>

    <SharePublishDialog v-model="dialogVisible" :share="editingShare" @saved="listRef?.reload()" />
  </div>
</template>

<style scoped lang="less">
.user-shares {
  padding: 20px 16px 40px;
}
.user-shares-inner {
  width: 100%;
  max-width: 720px;
  margin: 0 auto;
}
.page-head {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
  padding: 16px 20px;
  background: #fff;
  border-radius: 16px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  h1 {
    font-size: 20px;
    font-weight: 700;
    color: #1f2329;
  }
}
.back {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 12px;
  border-radius: 999px;
  font-size: 13px;
  color: #666;
  cursor: pointer;
  transition: all 0.2s;
  &:hover {
    background: #FFF3E0;
    color: #C3272B;
  }
}
.toolbar {
  display: flex;
  justify-content: flex-end;
  margin-bottom: 14px;
}
.el-button--primary {
  background-color: #C3272B;
  border-color: #C3272B;
  &:hover,
  &:focus {
    background-color: #D64A4F;
    border-color: #D64A4F;
  }
}
@media (max-width: 600px) {
  .user-shares {
    padding: 14px 10px 30px;
  }
  .page-head {
    padding: 12px 14px;
    h1 {
      font-size: 18px;
    }
  }
}
</style>
