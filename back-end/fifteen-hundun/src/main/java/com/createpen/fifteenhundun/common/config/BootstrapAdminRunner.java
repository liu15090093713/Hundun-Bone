package com.createpen.fifteenhundun.common.config;

import com.createpen.fifteenhundun.common.util.PasswordUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 首个管理员引导：
 * 数据库里一个超级管理员都没有时，用环境变量 BOOTSTRAP_ADMIN_PASSWORD 创建用户名 admin 的超级管理员。
 * 已存在超级管理员后本组件不做任何事（即使环境变量还在，也不会重置密码）。
 * <p>
 * 管理员登录后可在后台生成邀请码，注册其他管理员。
 */
@Slf4j
@Component
public class BootstrapAdminRunner implements ApplicationRunner {

    static final String USERNAME = "admin";
    static final int SUPER_ADMIN = 3;
    static final int MIN_PASSWORD_LENGTH = 8;

    private final JdbcTemplate jdbcTemplate;
    private final String bootstrapPassword;

    public BootstrapAdminRunner(JdbcTemplate jdbcTemplate,
                                @Value("${app.bootstrap.admin-password:}") String bootstrapPassword) {
        this.jdbcTemplate = jdbcTemplate;
        this.bootstrapPassword = bootstrapPassword == null ? "" : bootstrapPassword.strip();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(ApplicationArguments args) {
        Integer superAdmins = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE status = ?", Integer.class, SUPER_ADMIN);
        if (superAdmins != null && superAdmins > 0) {
            log.debug("已存在超级管理员，跳过引导");
            return;
        }
        if (bootstrapPassword.isEmpty()) {
            log.warn("数据库中没有超级管理员，且未设置 BOOTSTRAP_ADMIN_PASSWORD，无法登录后台管理");
            return;
        }
        if (bootstrapPassword.length() < MIN_PASSWORD_LENGTH) {
            log.error("BOOTSTRAP_ADMIN_PASSWORD 至少 {} 位，跳过引导", MIN_PASSWORD_LENGTH);
            return;
        }
        Integer taken = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE username = ?", Integer.class, USERNAME);
        if (taken != null && taken > 0) {
            log.error("用户名 {} 已被占用，无法引导创建超级管理员", USERNAME);
            return;
        }
        jdbcTemplate.update(
                "INSERT INTO users (username, password_hash, status, created_at, updated_at) VALUES (?, ?, ?, NOW(), NOW())",
                USERNAME, PasswordUtil.addMi(bootstrapPassword), SUPER_ADMIN);
        log.info("已创建初始超级管理员 admin，请登录后立即修改密码，并从环境变量中移除 BOOTSTRAP_ADMIN_PASSWORD");
    }
}
