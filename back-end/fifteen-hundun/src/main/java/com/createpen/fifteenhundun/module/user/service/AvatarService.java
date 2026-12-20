package com.createpen.fifteenhundun.module.user.service;

import com.createpen.fifteenhundun.module.user.pojo.Entity.UserAvatar;
import org.springframework.web.multipart.MultipartFile;

/**
 * 用户头像：上传、读取、恢复默认
 */
public interface AvatarService {

    /** 上传（或替换）当前用户的头像，返回可以直接放进 img 的地址 */
    String upload(MultipartFile file);

    /** 恢复默认头像：删掉图片并把用户资料里的地址清空 */
    void reset();

    /** 按地址片段取图片，找不到时返回 null（不需要登录） */
    UserAvatar findByToken(String token);
}
