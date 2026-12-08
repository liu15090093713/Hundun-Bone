import router from '@/router/index.js'
import {useUserStore} from '@/stores/user.js'

export const loginRouterPush = async () => {
  const userStore = useUserStore()

  if(userStore.userInfo.status === 3 || userStore.userInfo.status === 2){
    await router.replace('/admin')
  }
  else{
    // 普通用户登录后直接进入时间流
    await router.replace('/user/feed')
  }
}
