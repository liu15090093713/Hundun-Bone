<script setup>
import { useUserStore } from '@/stores/user.js'
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import defaultAvatar from '@/assets/img/common/user.jpg'
import { User, Promotion, Star } from '@element-plus/icons-vue'
import { resolveAvatar } from '@/utils/shareTime.js'
import { resetAvatarAPI, uploadAvatarAPI } from '@/api/user.js'

const userStore = useUserStore()
const router = useRouter()

// 头像：优先用自己上传的，没有就用默认图
const avatarSrc = computed(() => resolveAvatar(userStore.userInfo?.avatarUrl) || defaultAvatar)
// 已经上传过头像时才显示"恢复默认"
const hasOwnAvatar = computed(() => !!resolveAvatar(userStore.userInfo?.avatarUrl))

const AVATAR_MAX = 5 * 1024 * 1024
const AVATAR_TYPES = ['image/jpeg', 'image/png', 'image/webp', 'image/gif', 'image/bmp']

const fileInput = ref(null)
const uploading = ref(false)

const pickAvatar = () => {
  if (uploading.value) return
  fileInput.value?.click()
}

// 选好图片后直接上传：后端会取中间的正方形、缩小到 256×256
const onFileChange = async (event) => {
  const file = event.target.files?.[0]
  // 清空选择，这样连着选同一张图也会触发
  event.target.value = ''
  if (!file) return
  if (!AVATAR_TYPES.includes(file.type)) {
    ElMessage.warning('请选择 JPG、PNG 或 WebP 图片')
    return
  }
  if (file.size > AVATAR_MAX) {
    ElMessage.warning('图片不能超过 5MB')
    return
  }
  uploading.value = true
  try {
    const res = await uploadAvatarAPI(file)
    userStore.setUserInfo({ ...userStore.userInfo, avatarUrl: res.data.avatarUrl })
    ElMessage.success('头像已更新')
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    uploading.value = false
  }
}

const resetAvatar = async () => {
  if (uploading.value) return
  try {
    await ElMessageBox.confirm('恢复后会用默认头像，原来上传的图片会被删除。', '恢复默认头像', {
      type: 'warning', confirmButtonText: '恢复默认', cancelButtonText: '取消'
    })
  } catch (e) {
    return
  }
  uploading.value = true
  try {
    await resetAvatarAPI()
    userStore.setUserInfo({ ...userStore.userInfo, avatarUrl: null })
    ElMessage.success('已恢复默认头像')
  } catch (e) {
    // 错误提示由请求拦截器统一处理
  } finally {
    uploading.value = false
  }
}

//定义 emit 事件
const emit = defineEmits(['change-operation-type'])

// 当前激活的菜单项索引
const activeIndex = ref(0)

// 菜单项列表。type=0 在右侧面板内切换；带 to 的项直接跳转页面
const menuItems = [
  { name: '账号管理', icon: User, type: 0 },
  { name: '我的分享', icon: Promotion, to: () => `/user/shares/${userStore.userInfo?.id}` },
  { name: '我的收藏', icon: Star, to: () => '/user/favorites' }
]

// 处理菜单项点击
const handleMenuClick = (index) => {
  const item = menuItems[index]
  if (item.to) {
    router.push(item.to())
    return
  }
  activeIndex.value = index
  emit('change-operation-type', item.type)
}
</script>

<template>
  <div class="left">
    <div class="user-msg">
      <div class="img-box" :class="{ 'img-box--busy': uploading }" @click="pickAvatar">
        <img :src="avatarSrc" alt="我的头像" />
        <div class="overlay">
          <span>{{ uploading ? '上传中…' : '更换头像' }}</span>
        </div>
        <input
          ref="fileInput"
          class="file-input"
          type="file"
          accept="image/jpeg,image/png,image/webp,image/gif,image/bmp"
          @change="onFileChange"
        >
      </div>
      <p class="avatar-tip">点头像可以更换，取图片正中间的正方形</p>
      <button v-if="hasOwnAvatar" class="avatar-reset" type="button" :disabled="uploading" @click="resetAvatar">
        恢复默认头像
      </button>
      <div class="username">
        {{ userStore.userInfo?.username || '' }}
        <span v-if="userStore.userInfo?.nickname">| {{ userStore.userInfo.nickname }}</span>
      </div>
      <div class="email">
        <span v-if="userStore.userInfo?.email">{{ userStore.userInfo.email }}</span>
      </div>
    </div>
    <el-divider />
    <div class="user-operation">
      <ul>
        <li
          v-for="(item, index) in menuItems"
          :key="index"
          :class="{ active: activeIndex === index }"
          @click="handleMenuClick(index)"
        >
          <el-icon :size="20"><component :is="item.icon" /></el-icon>
          <span>{{ item.name }}</span>
        </li>
      </ul>
    </div>
  </div>
</template>
<style scoped lang="less">
.left {
  .user-msg {
    margin-bottom: 15px;
    padding: 20px;
    display: flex;
    align-items: center;
    justify-content: center;
    flex-direction: column;
    .img-box {
      position: relative;
      margin-bottom: 15px;
      width: 160px;
      height: 160px;
      border-radius: 50%;
      overflow: hidden;
      cursor: pointer;

      img {
        width: 100%;
        height: 100%;
        object-fit: cover;
      }

      .overlay {
        position: absolute;
        top: 0;
        left: 0;
        width: 100%;
        height: 100%;
        background-color: rgba(0, 0, 0, 0.5);
        display: flex;
        align-items: center;
        justify-content: center;
        opacity: 0;
        transition: opacity 0.3s ease;

        span {
          color: #fff;
          font-size: 20px;
        }
      }

      .file-input {
        display: none;
      }

      &--busy {
        cursor: progress;
      }

      &:hover {
        .overlay {
          opacity: 1;
        }
      }
    }
    // 头像下方的小字提示与"恢复默认"
    .avatar-tip {
      margin: -6px 0 8px;
      font-size: 12px;
      color: #9A8F86;
      text-align: center;
    }
    .avatar-reset {
      margin-bottom: 10px;
      padding: 6px 14px;
      border: 1px solid #E2D9D0;
      border-radius: 14px;
      background: transparent;
      color: #8A7A6E;
      font-size: 13px;
      cursor: pointer;
      transition: color 0.15s, border-color 0.15s;

      &:hover:not(:disabled) {
        border-color: #C3272B;
        color: #C3272B;
      }

      &:disabled {
        opacity: 0.5;
        cursor: not-allowed;
      }
    }
    .username {
      font-size: 25px;
      font-weight: 600;
    }
  }
  .user-operation{
    ul{
      display: flex;
      flex-direction: column;

      width: 100%;
      li{
        position: relative;
        margin: 12px 8%;
        padding: 14px 20px;
        border-radius: 12px;
        min-height: 24px;
        width: 84%;

        background: linear-gradient(135deg, #fff5eb 0%, #ffe8d0 100%);
        border: none;
        box-shadow: 0 2px 8px rgba(255, 167, 103, 0.15);

        color: #5A4A42;
        font-weight: 600;
        font-size: 15px;
        text-align: center;
        line-height: 1.5;

        display: flex;
        align-items: center;
        justify-content: center;
        gap: 8px;

        cursor: pointer;
        transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
        overflow: hidden;

        &::before {
          content: '';
          position: absolute;
          top: 0;
          left: -100%;
          width: 100%;
          height: 100%;
          background: linear-gradient(90deg, transparent, rgba(255, 255, 255, 0.6), transparent);
          transition: left 0.5s;
        }

        &:hover {
          transform: translateY(-2px) scale(1.02);
          box-shadow: 0 6px 16px rgba(255, 167, 103, 0.3);
          background: linear-gradient(135deg, #ffe8d0 0%, #ffd9b3 100%);

          &::before {
            left: 100%;
          }
        }

        &.active {
          background: linear-gradient(135deg, #C3272B 0%, #B91F24 100%);
          box-shadow: 0 4px 16px rgba(195, 39, 43, 0.45);
          color: #ffffff;
          font-weight: 700;
          transform: scale(1.05);

          &::before {
            background: linear-gradient(90deg, transparent, rgba(255, 255, 255, 0.3), transparent);
          }

          &:hover {
            transform: translateY(-3px) scale(1.05);
            box-shadow: 0 8px 24px rgba(195, 39, 43, 0.6);
            background: linear-gradient(135deg, #D63A3F 0%, #C3272B 100%);
          }

          &:active {
            transform: translateY(0) scale(1.02);
          }
        }

        &:active {
          transform: translateY(0) scale(0.98);
        }

        span {
          font-size: 15px;
        }
      }
    }
  }

}

// 窄屏：左侧栏变成顶部的一条，头像与名字横排，菜单也横排，省出竖直空间
@media (max-width: 900px) {
  .left {
    .user-msg {
      flex-direction: row;
      flex-wrap: wrap;
      justify-content: flex-start;
      gap: 6px 14px;
      margin-bottom: 6px;
      padding: 14px 16px;

      .img-box {
        width: 76px;
        height: 76px;
        margin-bottom: 0;
      }

      .avatar-tip {
        width: 100%;
        margin: 0;
        text-align: left;
      }

      .avatar-reset {
        margin: 0;
      }

      .username {
        font-size: 18px;
      }
    }

    :deep(.el-divider) {
      margin: 10px 0;
    }

    .user-operation ul {
      flex-direction: row;
      flex-wrap: wrap;
      gap: 8px;

      li {
        width: auto;
        min-height: 20px;
        margin: 0;
        padding: 8px 14px;
        font-size: 14px;
        flex: 1 1 auto;
      }
    }
  }
}
</style>
