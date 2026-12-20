<script setup>
import router from '@/router/index.js'
import { useUserStore } from '@/stores/user.js'
import { useNotificationStore } from '@/stores/notification.js'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import defaultAvatar from '@/assets/img/common/user.jpg'
import { Bell, Search, User, SwitchButton } from '@element-plus/icons-vue'
import { logout } from '@/utils/login/logout.js'
import { resolveAvatar } from '@/utils/shareTime.js'

const userStore = useUserStore()
const notificationStore = useNotificationStore()

const avatarSrc = computed(() => resolveAvatar(userStore.userInfo?.avatarUrl) || defaultAvatar)

// 铃铛上的未读数：进入页面时取一次，之后每分钟刷新一次；切回这个标签页时立即刷新
const POLL_INTERVAL = 60 * 1000
let timer = null
const refreshWhenVisible = () => {
  if (document.visibilityState === 'visible') notificationStore.refresh()
}
onMounted(() => {
  notificationStore.refresh()
  timer = setInterval(refreshWhenVisible, POLL_INTERVAL)
  document.addEventListener('visibilitychange', refreshWhenVisible)
})
onBeforeUnmount(() => {
  clearInterval(timer)
  document.removeEventListener('visibilitychange', refreshWhenVisible)
})

const bellLabel = computed(() => {
  const n = notificationStore.unread
  return n > 0 ? `${n} 条未读通知` : '通知'
})

const handleCommand =  async (command) => {
  if (command === 'info') {
    router.push('/user/info')
  } else if (command === 'shares') {
    if (userStore.userInfo?.id) router.push(`/user/shares/${userStore.userInfo.id}`)
  } else if (command === 'logout') {
    await logout()
  }
}

const list=[
  { id: 1, name:'分享广场' ,to:'/user/feed'},
  { id: 2, name:'我的收藏' ,to:'/user/favorites'},
  { id: 3, name:'帮助' ,to:'/help'}
]
const handleRouter = async (to)=>{
  if (to) {
    await router.push(to)
  }
}

// 顶栏搜索框：回车或点击搜索后跳到搜索页，结果在搜索页里显示
const searchText = ref('')
const submitSearch = () => {
  const text = searchText.value.trim()
  if (!text) return
  searchText.value = ''
  router.push({ path: '/user/search', query: { q: text } })
}
</script>

<template>
  <div class="header" >
    <div class="logo-box" @click="router.push('/user/feed')" role="link" aria-label="拾光，回到时间流">
      <img src="@/assets/img/common/logo-wolf.png" alt="">
      <span class="logo-name">拾光</span>
    </div>
    <div class="main">
      <ul>
        <li v-for="(item) in list"
          @click="handleRouter(item.to)">
          <span>{{item.name}}</span>
        </li>
      </ul>
      <form class="search-box" role="search" @submit.prevent="submitSearch">
        <el-icon aria-hidden="true"><Search /></el-icon>
        <input
          v-model="searchText"
          type="search"
          maxlength="50"
          placeholder="搜索分享或作者"
          aria-label="搜索分享或作者"
          autocomplete="off"
        >
      </form>
    </div>
    <div class="right">
      <router-link class="bell search-entry" to="/user/search" aria-label="搜索" title="搜索">
        <el-icon><Search /></el-icon>
      </router-link>
      <router-link class="bell" to="/user/notifications" :aria-label="bellLabel" :title="bellLabel">
        <el-icon><Bell /></el-icon>
        <span v-if="notificationStore.unread > 0" class="bell-badge">
          {{ notificationStore.unread > 99 ? '99+' : notificationStore.unread }}
        </span>
      </router-link>
      <el-dropdown v-if="userStore.userInfo" @command="handleCommand" trigger="hover">
      <div class="user-box">
        <img :src="avatarSrc" alt="User">
        <span class="username">{{ userStore.userInfo.nickname||userStore.userInfo.username}}</span>
      </div>
      <template #dropdown>
        <el-dropdown-menu class="custom-dropdown">
          <el-dropdown-item command="info">
            <el-icon><User /></el-icon>
            <span>个人信息</span>
          </el-dropdown-item>
          <el-dropdown-item command="shares">
            <el-icon><Promotion /></el-icon>
            <span>我的分享</span>
          </el-dropdown-item>
          <el-dropdown-item divided command="logout">
            <el-icon><SwitchButton /></el-icon>
            <span>退出登录</span>
          </el-dropdown-item>
        </el-dropdown-menu>
      </template>
    </el-dropdown>
    </div>
  </div>
</template>

<style scoped lang="less">
  .header{
    display: flex;
    justify-content: space-between;
    position:fixed;
    height: 80px;
    width: 100%;
    //不透明度
    opacity: 0.95;
    background-color: #FFF8E8;
    overflow: hidden;
    z-index: 999;
    border-radius: 0 0 40px 40px;
    box-shadow: 0 4px 12px rgba(0, 0, 0, 0.05);
    // 右侧：通知铃铛 + 头像菜单
    .right{
      display: flex;
      align-items: center;
    }
    .bell{
      position: relative;
      display: flex;
      align-items: center;
      justify-content: center;
      width: 44px;
      height: 44px;
      margin-right: 22px;
      border-radius: 22px;
      color: inherit;
      font-size: 22px;
      transition: background-color 0.15s, color 0.15s;
      &:hover{
        background-color: rgba(195, 39, 43, 0.1);
        color: #C3272B;
      }
    }
    // 搜索图标与铃铛样式相同；它只在窄屏显示（窄屏下顶栏放不下搜索框），所以放在 .bell 之后
    .search-entry{
      display: none;
    }
    .bell-badge{
      position: absolute;
      top: 1px;
      right: -2px;
      min-width: 20px;
      height: 20px;
      padding: 0 6px;
      border-radius: 10px;
      background-color: #C3272B;
      color: #FFF9EC;
      font-size: 12px;
      line-height: 20px;
      text-align: center;
      font-family: "Courier New", Menlo, monospace;
      // 超过 99 时显示 99+，不让数字撑开铃铛
      max-width: 44px;
      overflow: hidden;
      white-space: nowrap;
    }
    .logo-box{
      display: flex;
      align-items: center;
      gap: 10px;
      margin:10px 10px 10px 50px;
      height: 60px;
      cursor: pointer;
      img{
        height: 60px;
      }
      // 名字用网页文字显示，任何尺寸下都清晰；换名字只改这一处
      .logo-name{
        font-family: "Noto Sans SC", "Microsoft YaHei", "PingFang SC", sans-serif;
        font-size: 28px;
        font-weight: 800;
        letter-spacing: 4px;
        line-height: 1;
        color: #1F1C18;
        white-space: nowrap;
        user-select: none;
      }
    }
    .user-box{
      display: flex;
      height: 60px;
      margin:10px 50px 10px 10px;
      cursor: pointer;
      outline: none;

      &:focus {
        outline: none;
      }

      img{
        height: 60px;
        border-radius:30px;
        overflow: hidden;
      }

      .username{
        margin-left: 10px;
        font-size: 20px;
        line-height: 60px;
        //禁止用户选择
        user-select: none;
        -webkit-user-select: none;
        -moz-user-select: none;
        -ms-user-select: none;
      }
    }
    .main{
      display: flex;
      align-items: center;
      // 搜索框：电脑宽度下显示；窄屏改用右侧的搜索图标（见下方媒体查询）
      .search-box{
        display: flex;
        align-items: center;
        gap: 6px;
        height: 40px;
        margin-left: 24px;
        padding: 0 14px;
        border: 1px solid #DCD7CC;
        border-radius: 20px;
        background-color: #FFFFFF;
        color: #6E675E;
        transition: border-color 0.15s, box-shadow 0.15s;

        &:focus-within{
          border-color: #C3272B;
          box-shadow: 0 0 0 3px rgba(195, 39, 43, 0.12);
        }

        .el-icon{
          font-size: 16px;
          flex-shrink: 0;
        }

        input{
          width: 170px;
          height: 38px;
          border: 0;
          outline: 0;
          background-color: transparent;
          color: #1F1C18;
          font-size: 14px;

          &::placeholder{
            color: #6E675E;
          }
        }
      }
      ul{
        display: flex;
        flex-direction: row;
        justify-content: center;

        height: 80px;
        line-height: 80px;
        //禁止用户选择
        user-select: none;
        -webkit-user-select: none;
        -moz-user-select: none;
        -ms-user-select: none;
        li{
          margin: 0 20px;
          &:hover{
            color: #C3272B;
          }
        }

      }
    }

    // 移除 el-dropdown 的默认边框
    :deep(.el-dropdown) {
      outline: none;

      &:focus {
        outline: none;
      }

      .el-dropdown-link {
        outline: none;
      }
    }

  }

  // 屏幕不够宽时，顶栏放不下搜索框，改用右侧的搜索图标
  @media (max-width: 1100px) {
    .header {
      .main .search-box {
        display: none;
      }

      .search-entry {
        display: flex;
      }
    }
  }

  // 手机窄屏：顶栏原本按电脑宽度排布，会被挤出屏幕；这里收紧留白
  @media (max-width: 760px) {
    .header {
      .logo-box {
        margin: 10px 10px 10px 16px;
        gap: 6px;

        img {
          height: 44px;
        }

        .logo-name {
          font-size: 21px;
          letter-spacing: 3px;
        }
      }

      .main ul li {
        margin: 0 10px;
        font-size: 15px;
        white-space: nowrap;
      }

      .bell {
        margin-right: 8px;
      }

      .user-box {
        margin: 10px 16px 10px 0;

        img {
          height: 44px;
          border-radius: 22px;
        }

        .username {
          font-size: 16px;
          line-height: 44px;
        }
      }
    }
  }

  // 更窄的屏幕放不下 Logo 和用户名，隐藏这两个装饰性的元素，保住导航、铃铛和头像
  @media (max-width: 600px) {
    .header {
      .logo-box,
      .username {
        display: none;
      }

      .main ul li {
        margin: 0 8px;
      }
    }
  }
</style>
