package com.createpen.fifteenhundun.module.user.pojo.Entity;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户头像：缩小后的图片直接存在数据库里，和账号数据一起备份。
 * token 是随机生成的地址片段，只有知道这个地址的人才能看到这张头像。
 */
@Data
@NoArgsConstructor
public class UserAvatar {

    /** 用户 ID，一个用户最多一张 */
    private Long userId;
    /** 随机地址片段，32 位十六进制 */
    private String token;
    /** 图片格式，目前固定是 image/jpeg */
    private String contentType;
    /** 图片内容（256×256 的 JPEG） */
    private byte[] data;
    private LocalDateTime updatedAt;
}
