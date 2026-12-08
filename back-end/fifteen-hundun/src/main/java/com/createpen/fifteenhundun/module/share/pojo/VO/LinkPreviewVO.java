package com.createpen.fifteenhundun.module.share.pojo.VO;

/**
 * 链接预览结果：抓取失败时 title/summary 为 null，由用户手填；existing 表示之前是否有人分享过同一链接
 */
public record LinkPreviewVO(String title, String summary, String existingUsername) {
}
