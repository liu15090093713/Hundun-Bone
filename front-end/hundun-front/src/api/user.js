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


