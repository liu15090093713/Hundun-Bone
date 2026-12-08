<script setup>
import { ref } from 'vue'
import { Promotion } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user.js'
import { getFeedAPI } from '@/api/share.js'
import ShareList from '@/views/share/ShareList.vue'
import SharePublishDialog from '@/views/share/SharePublishDialog.vue'

/**
 * 时间流：登录后的首页。所有分享按发布时间倒序排列
 */
const userStore = useUserStore()
const listRef = ref(null)
const dialogVisible = ref(false)
const editingShare = ref(null)

const openCompose = () => {
  editingShare.value = null
  dialogVisible.value = true
}

const openEdit = (share) => {
  editingShare.value = share
  dialogVisible.value = true
}

const onSaved = (share) => {
  if (editingShare.value) {
    listRef.value?.reload()
  } else {
    // 新发布的插到最前面，不必整页刷新
    listRef.value?.prepend(share)
  }
}
</script>

<template>
  <div class="feed">
    <div class="feed-inner">
      <section class="hero">
        <div class="hero-text">
          <h1>今天看到什么有意思的？</h1>
          <p>{{ userStore.userInfo?.nickname || userStore.userInfo?.username }}，把好东西分享出来，或者逛逛别人发现了什么</p>
        </div>
        <el-button type="primary" round size="large" @click="openCompose">
          <el-icon style="margin-right: 6px;"><Promotion /></el-icon>分享
        </el-button>
      </section>

      <ShareList ref="listRef" :fetcher="getFeedAPI" empty-text="还没有人分享，来发第一条吧">
        <template #empty>
          <p class="empty-title">这里还空着</p>
          <p class="empty-text">把你今天看到的有意思的项目或链接分享出来吧</p>
          <el-button type="primary" round @click="openCompose">
            <el-icon style="margin-right: 6px;"><Promotion /></el-icon>发第一条
          </el-button>
        </template>
      </ShareList>
    </div>

    <SharePublishDialog
      v-model="dialogVisible"
      :share="editingShare"
      @saved="onSaved"
    />
  </div>
</template>

<style scoped lang="less">
.feed {
  padding: 20px 16px 40px;
}
.feed-inner {
  width: 100%;
  max-width: 720px;
  margin: 0 auto;
}
.hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  padding: 20px 24px;
  background: #fff;
  border-radius: 16px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.05);
  .hero-text {
    min-width: 0;
    h1 {
      font-size: 22px;
      font-weight: 700;
      color: #1f2329;
    }
    p {
      margin-top: 6px;
      font-size: 14px;
      color: #777;
    }
  }
}
.empty-title {
  font-size: 18px;
  font-weight: 600;
  color: #333;
}
.empty-text {
  margin: 10px 0 20px;
  font-size: 14px;
  color: #999;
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
  .feed {
    padding: 14px 10px 30px;
  }
  .hero {
    flex-direction: column;
    align-items: stretch;
    padding: 16px;
    h1 {
      font-size: 19px;
    }
    .el-button {
      width: 100%;
    }
  }
}
</style>
