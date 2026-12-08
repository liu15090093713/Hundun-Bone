package com.createpen.fifteenhundun.module.share.service;

import com.createpen.fifteenhundun.module.share.pojo.DTO.SharePublishDTO;
import com.createpen.fifteenhundun.module.share.pojo.VO.PageResult;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareReactionVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareVO;

public interface ShareService {

    /** 发布一条分享 */
    ShareVO publish(SharePublishDTO dto);

    /** 作者修改自己的分享，返回修改后的内容 */
    ShareVO update(Long id, SharePublishDTO dto);

    /** 删除：作者本人或管理员。软删除 */
    void delete(Long id);

    /** 管理员恢复已删除的分享 */
    void restore(Long id);

    /** 时间流 */
    PageResult<ShareVO> feed(int page, int size);

    /** 某个用户的分享 */
    PageResult<ShareVO> byUser(Long userId, int page, int size);

    /** 当前用户的收藏 */
    PageResult<ShareVO> favorites(int page, int size);

    /** 已删除的分享（管理员） */
    PageResult<ShareVO> deleted(int page, int size);

    /** 点赞 / 取消点赞 */
    ShareReactionVO toggleLike(Long id, boolean like);

    /** 收藏 / 取消收藏 */
    ShareReactionVO toggleFavorite(Long id, boolean favorite);

    ShareVO requireVisible(Long id);
}
