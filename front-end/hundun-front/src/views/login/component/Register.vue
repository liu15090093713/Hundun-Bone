<script setup>
import { reactive, ref, watch, nextTick, onMounted, onBeforeUnmount } from 'vue'
import { useUserStore } from '@/stores/user.js'
import { useRouter } from 'vue-router'
import { ArrowLeft, QuestionFilled, Message, View, Hide } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { addUser, getRegisterCaptchaConfig } from '@/api/user.js'
import { addAdmin } from '@/api/admin.js'

// 定义 emits
const emit = defineEmits(['changeLoginType','changeDialogShow'])

const handleBack = () => {
  emit('changeLoginType', 'username-password')
}


//表单相关
const form = reactive({
  importantPassword: '',
  username: '',
  password: '',
  passwordAgain:'',
  phone:'',
  email: '',
  // 蜜罐字段：真人不可见、始终为空；被自动填写即判定为机器人
  websiteUrl: '',
  // 人机验证令牌（Cloudflare Turnstile），由后端强制校验
  turnstileToken: ''
})

//人机验证（Cloudflare Turnstile）相关
const captchaEnabled = ref(false)
const captchaSiteKey = ref('')
const captchaFailed = ref(false)
const turnstileEl = ref(null)
let turnstileWidgetId = null

const loadTurnstileScript = () => {
  if (window.turnstile) return Promise.resolve()
  if (!loadTurnstileScript.pending) {
    loadTurnstileScript.pending = new Promise((resolve, reject) => {
      const script = document.createElement('script')
      script.src = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit'
      script.async = true
      script.defer = true
      script.onload = () => resolve()
      script.onerror = () => {
        loadTurnstileScript.pending = null
        reject(new Error('turnstile script load failed'))
      }
      document.head.appendChild(script)
    })
  }
  return loadTurnstileScript.pending
}

const renderTurnstile = async () => {
  if (!captchaEnabled.value || adminOrNot.value || turnstileWidgetId !== null) return
  try {
    await loadTurnstileScript()
  } catch (e) {
    captchaFailed.value = true
    return
  }
  await nextTick()
  if (!turnstileEl.value || turnstileWidgetId !== null) return
  turnstileWidgetId = window.turnstile.render(turnstileEl.value, {
    sitekey: captchaSiteKey.value,
    callback: (token) => {
      form.turnstileToken = token
      captchaFailed.value = false
    },
    // 令牌有效期约 5 分钟，过期后必须重新验证
    'expired-callback': () => { form.turnstileToken = '' },
    'error-callback': () => {
      form.turnstileToken = ''
      captchaFailed.value = true
    }
  })
}

// 注册被拒后令牌已作废，重置组件让用户重新验证
const resetTurnstile = () => {
  form.turnstileToken = ''
  if (turnstileWidgetId !== null && window.turnstile) {
    window.turnstile.reset(turnstileWidgetId)
  }
}

const removeTurnstile = () => {
  if (turnstileWidgetId !== null && window.turnstile) {
    window.turnstile.remove(turnstileWidgetId)
  }
  turnstileWidgetId = null
  form.turnstileToken = ''
}
//表单验证相关
const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 1, max: 10, message: '长度在 1 到 10 个字符', trigger: 'blur' },
  ],
  importantPassword: [
    { min: 6, max: 20, message: '长度在 6 到 20 个字符', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '长度在 6 到 20 个字符', trigger: 'blur' },
  ],
  passwordAgain: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    { min: 6, max: 20, message: '长度在 6 到 20 个字符', trigger: 'blur' },
    {
      trigger: 'blur',
      validator: (rule, value, callback) => {
        if (value !== form.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      }
    }
  ],

  phone: [
    {
      trigger: 'blur',
      validator: (rule, value, callback) => {
        // 如果为空，直接通过验证
        if (!value || value === '') {
          callback()
          return
        }
        const phoneStr = String(value).replace(/\s+/g, '')
        if (!/^1[3456789]\d{9}$/.test(phoneStr)) {
          callback(new Error('请输入正确的手机号'))
        } else {
          callback()
        }
      }
    }
  ],
  email: [
    {
      trigger: 'blur',
      validator: (rule, value, callback) => {
        // 如果为空，直接通过验证
        if (!value) {
          callback()
          return
        }
        if (!/^[a-zA-Z0-9._-]+@[a-zA-Z0-9_-]+(\.[a-zA-Z0-9_-]+)+$/.test(value)) {
          callback(new Error('请输入正确的邮箱'))
        } else {
          callback()
        }
      }
    }
  ]
}

//按钮相关
const userStore = useUserStore()
const router = useRouter()
const formRef = ref(null)
const adminOrNot =ref(false)
// 密码显示控制
const showPassword = ref(false)
const showPasswordAgain = ref(false)
watch(adminOrNot, (newVal) => {
  // 0:index
  emit('changeDialogShow', [0,newVal])
  // 管理员注册凭邀请码，不需要人机验证；切回普通用户注册时重新渲染组件
  if (newVal) {
    removeTurnstile()
  } else {
    renderTurnstile()
  }
})
const dialogVisible = ref(false)
watch(dialogVisible, (newVal) => {
    emit('changeDialogShow', [1,newVal])
})

onMounted(async () => {
  try {
    const res = await getRegisterCaptchaConfig()
    captchaEnabled.value = !!res.data?.enabled
    captchaSiteKey.value = res.data?.siteKey || ''
  } catch (e) {
    // 配置拉取失败时按未开启处理，后端仍会强制校验，不会形成绕过
    captchaEnabled.value = false
    return
  }
  await renderTurnstile()
})

onBeforeUnmount(() => {
  removeTurnstile()
})


const handleRegister = async () => {
  const valid = await formRef.value.validate()
  if (!valid) {
    console.log('表单验证失败')
    return false
  }
  console.log(form.importantPassword)
  console.log(adminOrNot.value)
  //管理员注册
  if (adminOrNot.value){
    const dto = {
      username: form.username,
      password: form.password,
      importantPassword: form.importantPassword
    }
    if (form.phone) {
      dto.phone = form.phone
    }
    if (form.email) {
      dto.email = form.email
    }
    await addAdmin(dto)
  }
  //用户注册
  else {
    if (captchaEnabled.value && !form.turnstileToken) {
      ElMessage.warning('请先完成人机验证')
      return false
    }
    const dto = {
      username: form.username,
      password: form.password,
      websiteUrl: form.websiteUrl
    }

    // 只有当手机号不为空时才添加
    if (form.phone) {
      dto.phone = form.phone
    }

    // 只有当邮箱不为空时才添加
    if (form.email) {
      dto.email = form.email
    }
    if (captchaEnabled.value) {
      dto.turnstileToken = form.turnstileToken
    }
    try {
      await addUser(dto)
    } catch (e) {
      // 错误提示由请求拦截器统一处理，这里只需重置已作废的人机验证令牌
      resetTurnstile()
      return false
    }

  }
  ElMessage.success(`欢迎!${form.username}`)
  await new Promise(resolve => setTimeout(resolve, 1000))
  handleBack()
}
</script>
<template>

  <div class="form">
    <el-form
      :model="form"
      :rules="rules"
      ref="formRef"
      label-width="auto"
      style="max-width: 600px">
      <ArrowLeft class="back-icon" @click="handleBack"/>
<!--   表头部分   -->
      <QuestionFilled class="help" @click="dialogVisible = true"/>
      <div class="logo-box">
        <img src="@/assets/img/login/zhuce.png" alt="">
      </div>
<!--   蜜罐字段：真人不可见且不可聚焦，自动填写所有输入框的脚本会被后端静默丢弃   -->
      <input
        v-model="form.websiteUrl"
        type="text"
        name="website-url"
        tabindex="-1"
        autocomplete="off"
        aria-hidden="true"
        class="hp-field"
      >
<!--   表单项   -->
      <el-form-item prop="importantPassword" v-if="adminOrNot">
        <el-input v-model.trim="form.importantPassword" placeholder="请输入管理员邀请码" prefix-icon="lock"></el-input>
      </el-form-item>
      <el-form-item prop="username">
        <el-input v-model.trim="form.username" placeholder="请输入用户名" prefix-icon="user" >
        </el-input>
      </el-form-item>
      <el-form-item prop="password">
        <el-input
          v-model.trim="form.password"
          placeholder="请输入密码"
          prefix-icon="lock"
          :type="showPassword ? 'text' : 'password'"
        >
          <template #suffix>
            <el-icon @click="showPassword = !showPassword" style="cursor: pointer; font-size: 18px;">
              <View v-if="!showPassword" />
              <Hide v-else />
            </el-icon>
          </template>
        </el-input>
      </el-form-item>
      <el-form-item prop="passwordAgain">
        <el-input
          v-model.trim="form.passwordAgain"
          placeholder="请再次输入密码"
          prefix-icon="lock"
          :type="showPasswordAgain ? 'text' : 'password'"
        >
          <template #suffix>
            <el-icon @click="showPasswordAgain = !showPasswordAgain" style="cursor: pointer; font-size: 18px;">
              <View v-if="!showPasswordAgain" />
              <Hide v-else />
            </el-icon>
          </template>
        </el-input>
      </el-form-item>
      <el-form-item prop="phone">
        <el-input v-model.trim="form.phone" placeholder="请输入手机号" prefix-icon="phone"></el-input>
      </el-form-item>
      <el-form-item prop="email">
        <el-input v-model.trim="form.email" placeholder="请输入邮箱" :prefix-icon="Message"></el-input>
      </el-form-item>
<!--   人机验证（仅普通用户注册且后端开启时渲染）   -->
      <div v-if="captchaEnabled && !adminOrNot" class="captcha-box">
        <div ref="turnstileEl"></div>
        <div v-if="captchaFailed" class="captcha-tip">人机验证加载失败，请检查网络后刷新页面重试</div>
      </div>
<!--   管理员注册开关   -->
      <el-switch
        v-model="adminOrNot"
        class="ml-2"
        inline-prompt
        style="--el-switch-on-color:  #C3272B; --el-switch-off-color: #AAA"
        active-text="以管理员身份注册"
        inactive-text="以用户身份注册"
      />
<!--   注册按钮    -->
      <el-button type="primary" @click="handleRegister">注册</el-button>
      <router-link to="/help">
        寻求帮助
      </router-link>
    </el-form>
  </div>
</template>

<style scoped lang="less">

.form{
  position: relative;
  padding: 50px;
  border-radius: 20px;
  background-color: #fff;
  box-shadow: 0 8px 25px rgba(0, 0, 0, 0.08);
  width: 460px;
  .back-icon{
    position: absolute;

    height: 30px;
    width: 30px;
  }
  .help{
    width: 2em;
    height: 1em;
    position: absolute;
    right: 10%;
    color: #666666;
  }
  .back-icon:hover,
  .help:hover{
    color: #C3272B
  }
  .logo-box{
    width: 50%;
    margin-right: 25%;
    margin-left: 25%;
    height: 100px;
    img{
      width: 100%;
      height: 100%;
      object-fit: contain;
    }

  }
  /* 蜜罐字段：移出可视区域且不可交互，但不能用 display:none（部分脚本会跳过隐藏字段） */
  .hp-field{
    position: absolute;
    left: -9999px;
    top: -9999px;
    width: 1px;
    height: 1px;
    opacity: 0;
    pointer-events: none;
  }
  .captcha-box{
    min-height: 65px;
    margin-bottom: 15px;
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    .captcha-tip{
      color: #C3272B;
      font-size: 12px;
    }
  }
  a{
    display: block;
    width: 25%;
    margin-left: 80%;
    color: #AAA;
  }
  a:hover{
    color: #666;
  }
  .el-switch{
    margin-left: 65%;
    margin-bottom: 10px;
  }
  /* 专门放大表单标签字体 */
  :deep(.el-form-item) {
    margin-bottom: 15px;
  }
  :deep(.el-input__inner) {
    font-size: 13px;
    height: 30px;
  }
    .el-button{
      width: 98%;
      background-color: #C3272B;
      border: none;
      margin-bottom: 20px;
    }
    .el-button:hover{
      background-color: #D64A4F;
    }
 }
</style>
