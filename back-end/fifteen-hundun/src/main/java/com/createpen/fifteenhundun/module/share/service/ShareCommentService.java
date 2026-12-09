package com.createpen.fifteenhundun.module.share.service;

import com.createpen.fifteenhundun.module.share.pojo.DTO.ShareCommentDTO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareCommentVO;

import java.util.List;

/**
 * 分享评论：查看 / 发表 / 修改 / 删除
 * <p>
 * 两层结构：一级评论直接评论分享；回复挂在某条一级评论下面，不能回复回复。
 * 权限约定：评论作者本人和管理员可以删除评论；分享的作者不能删除别人的评论。
 */
public interface ShareCommentService {

    /** 某条分享下的全部评论（一级评论在前，回复归在对应的一级评论下面） */
    List<ShareCommentVO> list(Long shareId);

    /** 发表评论；parentId 为空表示一级评论，否则回复那条一级评论 */
    ShareCommentVO add(Long shareId, ShareCommentDTO dto);

    /** 修改自己的评论 */
    ShareCommentVO update(Long shareId, Long commentId, ShareCommentDTO dto);

    /** 删除评论：作者本人或管理员 */
    void delete(Long shareId, Long commentId);
}
