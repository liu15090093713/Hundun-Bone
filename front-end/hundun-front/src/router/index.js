import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user.js'
import { ElMessage } from 'element-plus'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path:'/',redirect:'/user/feed'},
    { path:'/login', component:()=>import('@/views/login/Login.vue')},
    { path:'/help', component:()=>import('@/views/help/Help.vue')},
    { path:'/admin',component:()=>import('@/views/admin/AdminLayout.vue')},
    {
      path:'/user',
      component:()=>import('@/views/user/UserHome.vue'),
      redirect:'/user/feed',
      children:[
        { path:'info', component:()=>import('@/views/user/component/Info/Info.vue')},
        // 时间流：登录后的首页
        { path:'feed', component:()=>import('@/views/share/Feed.vue')},
        // 我的收藏
        { path:'favorites', component:()=>import('@/views/share/Favorites.vue')},
        // 某个用户的分享（我的分享 / TA 的分享共用）
        { path:'shares/:userId', component:()=>import('@/views/share/UserShares.vue')},
        // 通知：被赞、被评论、被回复
        { path:'notifications', component:()=>import('@/views/share/Notifications.vue')},
        // 搜索分享与作者
        { path:'search', component:()=>import('@/views/share/Search.vue')},
      ]
    },
  ],
})

router.beforeEach(async (to) => {
  const userStore = useUserStore()

  // 未登录的情况
  if (!userStore.token) {
    // 如果访问的是 login 或 help 页面，直接放行
    if (to.path === '/login' || to.path === '/help') {
      return true
    }
    // 其他页面重定向到登录页
    return '/login'
  }

  // 已登录的情况
  // 如果访问登录页，那就把pinia清空
  if (to.path === '/login') {
    userStore.setUserInfo({})
    userStore.setToken('')
    return true
  }

  if(to.path === '/admin'){
    if(Number(userStore.userInfo.status) < 2){
      ElMessage.error("您无权访问这里...请您离开...")
      userStore.setUserInfo({})
      userStore.setToken('')
      return '/login'
    }
  }

  // 放行
  return true
})

export default router
