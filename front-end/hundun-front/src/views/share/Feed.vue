<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { CollectionTag, Promotion } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user.js'
import { getFeedAPI } from '@/api/share.js'
import ForumShell from '@/views/share/ForumShell.vue'
import ShareList from '@/views/share/ShareList.vue'
import ShareComposer from '@/views/share/ShareComposer.vue'
import SharePublishDialog from '@/views/share/SharePublishDialog.vue'

/**
 * 时间流：登录后的首页。所有分享按发布时间倒序排列
 */
const router = useRouter()
const userStore = useUserStore()

const listRef = ref(null)
const dialogVisible = ref(false)
const editingShare = ref(null)

const openComposeLink = () => {
  editingShare.value = null
  dialogVisible.value = true
}

const openEdit = (share) => {
  editingShare.value = share
  dialogVisible.value = true
}

const onSaved = (share) => {
  if (editingShare.value) {
    // 编辑后位置不变，整页重新加载最简单
    listRef.value?.reload()
  } else {
    // 新发布的插到最前面，不必整页刷新
    listRef.value?.prepend(share)
  }
}

const goMine = () => {
  if (userStore.userInfo?.id) router.push(`/user/shares/${userStore.userInfo.id}`)
}
</script>

<template>
  <ForumShell>
    <h1 class="forum-visually-hidden">分享广场</h1>

    <ShareComposer @published="listRef?.prepend($event)" @compose-link="openComposeLink" />

    <ShareList
      ref="listRef"
      :fetcher="getFeedAPI"
      @edit="openEdit"
    >
      <template #empty>
        <p class="forum-empty__title">这里还空着</p>
        <p class="forum-empty__text">把你今天看到的有意思的项目或网址分享出来吧。</p>
        <button class="forum-btn forum-btn--ghost" type="button" @click="openComposeLink">
          <el-icon><Promotion /></el-icon>分享一个网址
        </button>
      </template>
    </ShareList>

    <template #aside>
      <router-link class="forum-side-link" to="/user/favorites">
        <span>我的收藏</span>
        <el-icon><CollectionTag /></el-icon>
      </router-link>
      <button class="forum-side-link" type="button" @click="goMine">
        <span>我的分享</span>
        <el-icon><Promotion /></el-icon>
      </button>
      <p class="forum-side-note">新注册的账号 10 分钟后可以发布。只能分享 http 或 https 开头的网址。</p>
    </template>
  </ForumShell>

  <SharePublishDialog v-model="dialogVisible" :share="editingShare" @saved="onSaved" />
</template>
