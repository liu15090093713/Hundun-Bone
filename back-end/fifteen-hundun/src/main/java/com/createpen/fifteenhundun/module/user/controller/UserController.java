package com.createpen.fifteenhundun.module.user.controller;

import com.createpen.fifteenhundun.common.anno.RateLimit;
import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.response.Result;
import com.createpen.fifteenhundun.module.admin.pojo.DTO.DeleteUsersDTO;
import com.createpen.fifteenhundun.module.auth.pojo.dto.RegisterDTO;
import com.createpen.fifteenhundun.module.auth.service.RegisterGuard;
import com.createpen.fifteenhundun.module.user.pojo.DTO.*;
import com.createpen.fifteenhundun.module.user.pojo.Entity.User;
import com.createpen.fifteenhundun.module.user.pojo.VO.RegisterCaptchaConfigVO;
import com.createpen.fifteenhundun.module.user.pojo.VO.RegisterVO;
import com.createpen.fifteenhundun.module.user.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;


@RestController
@RequestMapping("/user")
@Slf4j
public class UserController {

    private final UserService userService;
    private final RegisterGuard registerGuard;

    public UserController(UserService userService, RegisterGuard registerGuard) {
        this.userService = userService;
        this.registerGuard = registerGuard;
    }

    /**
     * 注册页人机验证配置（无需登录）。只告诉前端要不要渲染组件以及用哪个 siteKey
     */
    @GetMapping("/register/captcha-config")
    public Result<RegisterCaptchaConfigVO> registerCaptchaConfig() {
        boolean enabled = registerGuard.isCaptchaEnabled();
        return Result.success(new RegisterCaptchaConfigVO(enabled, enabled ? registerGuard.getSiteKey() : null));
    }

    @RateLimit(count = 5, time = 60, key = "register:user")
    @PostMapping("/register")
    public Result<RegisterVO> register(@Valid @RequestBody RegisterDTO dto, HttpServletRequest request)
    {
        //1 蜜罐命中：返回与成功一致的响应，但不创建账号（不向机器人暴露被识别的原因）
        if (registerGuard.isBot(dto, request)) {
            return Result.success(new RegisterVO(dto.getUsername()));
        }
        //2 人机验证：开启后由后端强制校验，失败抛 CaptchaException → 400
        registerGuard.verifyCaptcha(dto, request);
        log.info("用户注册");
        log.info("已经接收到请求:RegisterDTO信息为{}",dto.toString());
        RegisterVO r = userService.register(dto);
        return Result.success(r);
    }



    @DeleteMapping
    public Result<Void> deleteUsers(@Valid @RequestBody DeleteUsersDTO dto) throws Exception {
        log.info("用户删除");
//        log.info("即将进行用户删除 捕获到信息:{}",dto);
        userService.deleteUsers(dto);
        return Result.success();
    }

    //上传用户头像的接口
    @PutMapping("/avatar")
    public Result<Void> updateAvatar(@RequestParam("file") MultipartFile file) {
        log.info("上传用户头像");
        userService.updateAvatar(file);
        return Result.success();
    }

    @GetMapping("/info")
    public Result<User> getUserInfo() {
        Long trueId = BaseContext.getCurrentId();
        log.info("被获取的用户id为{}",trueId);
        User u = userService.selectUserById(trueId);
        return Result.success(u);
    }
    @PutMapping("/nickname")
    public Result<Void> updateNickname(@RequestBody @Valid PutDTO dto) {
        log.info("修改用户昵称");
        userService.updateNickname(dto);
        return Result.success();
    }
    @PutMapping("/email")
    public Result<Void> updateEmail(@RequestBody @Valid PutDTO dto) {
        log.info("修改用户邮箱");
        userService.updateEmail(dto);
        return Result.success();
    }
    @PutMapping("/phone")
    public Result<Void> updatePhone(@RequestBody @Valid PutDTO dto) {
        log.info("修改用户手机号");
        userService.updatePhone(dto);
        return Result.success();
    }
    @RateLimit(count = 5, time = 60, key = "user:password-update")
    @PutMapping("/password")
    public Result<Void> updatePassword(@RequestBody @Valid UpdatePasswordDTO dto) {
        log.info("修改用户密码");
        userService.updatePassword(dto);
        return Result.success();
    }

}
