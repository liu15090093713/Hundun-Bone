package com.createpen.fifteenhundun.common.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 前端的页面路由。前端用的是浏览器历史模式（地址栏里没有 #），直接打开或刷新
 * /user/feed 这类地址时，服务器上并没有对应的文件，这里统一回到 index.html，由前端自己显示对应的页面。
 * 这里不是 RestController，所以不带 /api 前缀，也不经过登录校验（是否已登录由前端路由守卫判断）。
 */
@Controller
public class SpaController {

    /** 与前端路由表保持一致：登录页、帮助页、个人中心下的各页面、后台 */
    @GetMapping({"/", "/login", "/help", "/user/**", "/admin/**"})
    public String index() {
        return "forward:/index.html";
    }
}
