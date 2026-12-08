<script setup>
import { ArrowLeft } from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import { getFavoritesAPI } from '@/api/share.js'
import ShareList from '@/views/share/ShareList.vue'

/**
 * 我的收藏：按收藏时间倒序
 */
const router = useRouter()

const back = () => {
  router.push('/user/feed')
}
</script>

<template>
  <div class="favorites">
    <div class="favorites-inner">
      <header class="page-head">
        <button class="back" type="button" aria-label="返回时间流" @click="back">
          <el-icon><ArrowLeft /></el-icon>返回
        </button>
        <h1>我的收藏</h1>
      </header>

      <ShareList
        :fetcher="getFavoritesAPI"
        empty-text="还没有收藏。逛的时候看到好东西，点「收藏」存下来"
      />
    </div>
  </div>
</template>

<style scoped lang="less">
.favorites {
  padding: 20px 16px 40px;
}
.favorites-inner {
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
@media (max-width: 600px) {
  .favorites {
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
