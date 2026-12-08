package com.createpen.fifteenhundun.module.auth.pojo.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class RegisterDTO {
    @NotBlank(message = "用户名不能为空")
    @Size(min = 1, max = 10, message = "用户名长度在1-10之间")
    //用户名会拼进OSS对象路径与各类缓存key，必须限制字符白名单
    @Pattern(regexp = "^[\\w\\u4e00-\\u9fa5-]{1,10}$", message = "用户名仅支持中英文、数字、下划线、连字符")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度在6-20之间")
    private String password;

//    @NotBlank(message = "测试密码不能为空")
//    @Size(min = 6, max = 20, message = "密码长度在6-20之间")
//    private String checkPassword;

    private String avatarUrl;

  // 手机号（可选）
@Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式错误")
private String phone;

// 邮箱（可选，唯一）
@Email(message = "邮箱格式错误")
private String email;

/**
 * Cloudflare Turnstile 前端令牌。开启人机验证后由后端强制向 Cloudflare 校验，
 * 缺失或不合法一律拒绝注册
 */
@Size(max = 2048, message = "人机验证令牌不合法")
private String turnstileToken;

/**
 * 蜜罐字段：页面上不可见、真人始终留空。被填写即判定为机器人，请求被静默丢弃
 */
@Size(max = 500, message = "请求不合法")
private String websiteUrl;


    //重写toString方法（不输出令牌类字段）
    @Override
    public String toString() {
        return "RegisterDTO{" +
                "username='" + username + '\'' +
                ", phone='" + phone + '\'' +
                ", email='" + email + '\'' +
                '}';
    }
}
