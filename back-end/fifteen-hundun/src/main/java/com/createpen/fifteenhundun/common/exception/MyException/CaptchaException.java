package com.createpen.fifteenhundun.common.exception.MyException;

/**
 * 人机验证未通过（令牌缺失、校验失败、已使用或验证服务不可用）
 */
public class CaptchaException extends RuntimeException {
    public CaptchaException(String message) {
        super(message);
    }
}
