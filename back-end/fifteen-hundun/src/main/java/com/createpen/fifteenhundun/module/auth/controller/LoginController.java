package com.createpen.fifteenhundun.module.auth.controller;

import com.createpen.fifteenhundun.common.anno.RateLimit;
import com.createpen.fifteenhundun.common.response.Result;
import com.createpen.fifteenhundun.module.auth.pojo.dto.LoginPhonePasswordDTO;
import com.createpen.fifteenhundun.module.auth.pojo.dto.LoginUsernamePasswordRequestDTO;
import com.createpen.fifteenhundun.module.user.pojo.VO.LoginRequestVO;
import com.createpen.fifteenhundun.module.auth.service.LoginService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Slf4j
@RestController
@RequestMapping("/user/login")
public class LoginController {
    private final LoginService loginService;

    public LoginController(LoginService loginService) {
        this.loginService = loginService;
    }
    @RateLimit(count = 10, time = 60, key = "login:username-password", resetOnSuccess = true)
    @PostMapping("/username-password")
    public Result<LoginRequestVO> loginUsernamePassword(@Valid @RequestBody LoginUsernamePasswordRequestDTO dto) {
        log.info("用户登录，用户名：{}", dto.getUsername());
        LoginRequestVO vo =  loginService.loginUsernamePassword(dto);
        return Result.success(vo);
    }

    @RateLimit(count = 10, time = 60, key = "login:phone-password", resetOnSuccess = true)
    @PostMapping("/phone-password")
    public Result<LoginRequestVO> loginPhonePassword(@Valid @RequestBody LoginPhonePasswordDTO dto)
    {
        LoginRequestVO  vo= loginService.loginPhonePassword(dto);
        log.info("手机密码登录成功");
        return Result.success(vo);
    }

    //登出
    @PostMapping("/logout")
    public Result<Void> logout(){
        log.info("开始登出");
        loginService.logout();
        return Result.success();
    }
}
