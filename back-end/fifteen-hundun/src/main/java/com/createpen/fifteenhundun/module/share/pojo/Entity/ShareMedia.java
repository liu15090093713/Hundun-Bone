package com.createpen.fifteenhundun.module.share.pojo.Entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 分享里的一张图片或一个视频。
 * <p>
 * 文件本体存放在磁盘（配置目录下的 {token} 文件），这里记录归属与元数据。
 * shareId 为空表示刚上传、还没发布，超过 24 小时会被定时任务清理。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ShareMedia {

    public static final int TYPE_IMAGE = 1;
    public static final int TYPE_VIDEO = 2;

    private Long id;
    private Long shareId;
    private Long userId;
    /** 1-图片 2-视频 */
    private Integer type;
    private String token;
    private String contentType;
    private Long fileSize;
    private Integer width;
    private Integer height;
    private Integer sortOrder;
    private LocalDateTime createdAt;
}
