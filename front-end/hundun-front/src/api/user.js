import request from '@/utils/request.js'

export const loginByUsernameAndPassword = async (username , password)=> {
  return await request.post(
     '/user/login/username-password',
     {
      username: username,
      password: password
    }
  )
}

export const loginByPhoneAndPassword = async (phone , password)=>{
  return await  request.post('/user/login/phone-password',
    {
    phone,
    password,
  })
}



export const logoutAPI = async ()=>{
  return await request.post('/user/login/logout')
}

export const addUser = async (user)=>{
  return await request.post('/user/register',user)
}

// 注册页人机验证配置：{ enabled, siteKey }（无需登录）
export const getRegisterCaptchaConfig = async ()=>{
  return await request.get('/user/register/captcha-config')
}

export const getUserInfoAPI = async () => {
  return await request.get('/user/info')
}



export const updateNicknameAPI = async (huh,password) => {
  return await request.put('/user/nickname', {
    huh,
    password
  })
}

export const updateEmailAPI = async (huh,password) => {
  return await request.put('/user/email', {
    huh,
    password
  })
}

export const updatePhoneAPI = async (huh,password) => {
  return await request.put('/user/phone', {
    huh,
    password
  })
}

// 修改密码：用原密码确认身份
export const updatePasswordAPI = async (oldPassword, password) => {
  return await request.put('/user/password', {
    oldPassword,
    password
  })
}

// 上传头像：图片会先被裁剪缩小再保存，返回 { avatarUrl }
export const uploadAvatarAPI = async (file) => {
  const form = new FormData()
  form.append('file', file)
  // 请求实例默认声明的是 JSON，这里必须改回表单类型；
  // 浏览器会自动补上分隔符，所以不要自己写 boundary
  return await request.post('/user/avatar', form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 30000
  })
}

// 恢复默认头像
export const resetAvatarAPI = async () => {
  return await request.delete('/user/avatar')
}


