package com.createpen.fifteenhundun.module.share.controller;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 视频 Range 预检：合法分段放行给 Spring 输出 206，越界/颠倒/语法非法一律 416
 */
class ShareMediaControllerTest {

    @Test
    void validRangesAreSatisfiable() {
        long total = 1000;
        assertTrue(ShareMediaController.isSatisfiableRange("bytes=0-99", total));
        assertTrue(ShareMediaController.isSatisfiableRange("bytes=999-999", total));
        assertTrue(ShareMediaController.isSatisfiableRange("bytes=500-", total));
        assertTrue(ShareMediaController.isSatisfiableRange("bytes=-100", total));
        assertTrue(ShareMediaController.isSatisfiableRange("bytes=0-9,100-109", total));
        // 结束位置超过文件长度时按文件末尾截断，仍可满足
        assertTrue(ShareMediaController.isSatisfiableRange("bytes=900-5000", total));
        // 后缀长度超过文件长度时返回整个文件，仍可满足
        assertTrue(ShareMediaController.isSatisfiableRange("bytes=-5000", total));
    }

    @Test
    void outOfBoundsRangesAreRejected() {
        long total = 1000;
        assertFalse(ShareMediaController.isSatisfiableRange("bytes=1000-", total));
        assertFalse(ShareMediaController.isSatisfiableRange("bytes=999999999-", total));
        assertFalse(ShareMediaController.isSatisfiableRange("bytes=0-", 0));
    }

    @Test
    void malformedRangesAreRejected() {
        long total = 1000;
        assertFalse(ShareMediaController.isSatisfiableRange("bytes=100-50", total));
        assertFalse(ShareMediaController.isSatisfiableRange("bytes=abc", total));
        assertFalse(ShareMediaController.isSatisfiableRange("items=0-10", total));
        assertFalse(ShareMediaController.isSatisfiableRange("bytes=0-9,abc", total));
        assertFalse(ShareMediaController.isSatisfiableRange("bytes=", total));
    }
}
