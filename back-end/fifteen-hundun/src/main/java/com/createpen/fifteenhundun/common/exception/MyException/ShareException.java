package com.createpen.fifteenhundun.common.exception.MyException;

/**
 * 分享业务异常：内容不合法、新用户冷静期内、无权修改他人分享、分享不存在或已删除等
 */
public class ShareException extends RuntimeException {
    public ShareException(String message) {
        super(message);
    }
}
