package com.createpen.fifteenhundun.module.auth.service;

import com.createpen.fifteenhundun.module.auth.pojo.dto.LoginPhonePasswordDTO;
import com.createpen.fifteenhundun.module.auth.pojo.dto.LoginUsernamePasswordRequestDTO;
import com.createpen.fifteenhundun.module.user.pojo.VO.LoginRequestVO;
import jakarta.validation.Valid;

/**
 * 登录方式：用户名+密码、手机号+密码。
 * 邮箱验证码登录已移除（内部工具不再依赖邮件服务）。
 */
public interface LoginService {
    LoginRequestVO loginPhonePassword(LoginPhonePasswordDTO dto);

    LoginRequestVO loginUsernamePassword(@Valid LoginUsernamePasswordRequestDTO l);

    void logout();
}
