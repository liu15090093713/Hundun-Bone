package com.createpen.fifteenhundun.module.share.service;

import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareMedia;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareMediaVO;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 分享的图片 / 视频。文件本体存在磁盘，数据库 share_media 只记录归属与元数据。
 */
public interface ShareMediaService {

    /** 上传一个图片或视频，返回可以直接访问的媒体信息；此时还未绑定到任何分享 */
    ShareMediaVO upload(MultipartFile file, int type);

    /** 移除刚上传、还没发布的媒体（同时删除磁盘文件） */
    void removeUnbound(String token);

    /** 读取公开访问所需的文件信息；不存在或文件已被删除时返回 null */
    MediaFile load(String token);

    /** 某条分享的媒体（按展示顺序）；没有时返回空列表 */
    List<ShareMediaVO> listByShare(Long shareId);

    /** 批量查询多条分享的媒体，按分享 id 分组 */
    Map<Long, List<ShareMediaVO>> mapByShares(List<Long> shareIds);

    /** 校验并返回本次要绑定的新媒体（属于当前用户、未绑定、数量合法），按传入顺序排列 */
    List<ShareMedia> resolveNewMedia(Long userId, List<String> tokens);

    /** 把新媒体按顺序绑定到刚创建的分享 */
    void bindNew(Long shareId, Long userId, List<ShareMedia> media);

    /** 某条分享当前已有的媒体记录（按展示顺序） */
    List<ShareMedia> listEntities(Long shareId);

    /**
     * 编辑时同步媒体：tokens 为 null 表示不改动媒体；否则 tokens 是编辑后的完整列表。
     * 不在新列表里的已有媒体会被删除（含磁盘文件），新上传的会被绑定，顺序按 tokens 排列。
     */
    List<ShareMedia> sync(Long shareId, Long userId, List<String> tokens);

    /** 清理超过 24 小时仍未发布的媒体，返回清理数量 */
    int cleanupExpired();

    /** 公开访问时需要的文件信息 */
    record MediaFile(Path path, String contentType, long size) {
    }
}
