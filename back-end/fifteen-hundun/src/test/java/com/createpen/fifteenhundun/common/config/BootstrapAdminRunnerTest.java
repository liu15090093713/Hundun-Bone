package com.createpen.fifteenhundun.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 首个管理员引导：只在没有任何超级管理员时创建一次
 */
class BootstrapAdminRunnerTest {

    private final org.springframework.jdbc.core.JdbcTemplate jdbc = mock(org.springframework.jdbc.core.JdbcTemplate.class);
    private final DefaultApplicationArguments args = new DefaultApplicationArguments();

    @Test
    void createsAdminWhenNoSuperAdminExists() throws Exception {
        when(jdbc.queryForObject(contains("COUNT(*) FROM users WHERE status"), eq(Integer.class), eq(3))).thenReturn(0);
        when(jdbc.queryForObject(contains("username = ?"), eq(Integer.class), eq("admin"))).thenReturn(0);

        new BootstrapAdminRunner(jdbc, "a-strong-password").run(args);

        verify(jdbc).update(eq("INSERT INTO users (username, password_hash, status, created_at, updated_at) VALUES (?, ?, ?, NOW(), NOW())"),
                eq("admin"), anyString(), eq(3));
    }

    @Test
    void doesNothingWhenSuperAdminAlreadyExists() throws Exception {
        when(jdbc.queryForObject(contains("COUNT(*) FROM users WHERE status"), eq(Integer.class), eq(3))).thenReturn(1);

        new BootstrapAdminRunner(jdbc, "a-strong-password").run(args);

        verify(jdbc, never()).update(anyString(), any(), any(), any());
    }

    @Test
    void doesNothingWithoutPasswordOrWithShortPassword() throws Exception {
        when(jdbc.queryForObject(contains("COUNT(*) FROM users WHERE status"), eq(Integer.class), eq(3))).thenReturn(0);

        new BootstrapAdminRunner(jdbc, "").run(args);
        new BootstrapAdminRunner(jdbc, "short").run(args);

        verify(jdbc, never()).update(anyString(), any(), any(), any());
    }
}
