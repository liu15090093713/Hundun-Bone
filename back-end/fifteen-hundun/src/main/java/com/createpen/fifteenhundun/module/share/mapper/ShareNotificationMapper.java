package com.createpen.fifteenhundun.module.share.mapper;

import com.createpen.fifteenhundun.common.anno.AutoLog;
import com.createpen.fifteenhundun.common.constant.ModuleNameConstant;
import com.createpen.fifteenhundun.common.constant.type.OperateTypeConstant;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareNotification;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareNotificationRow;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 站内通知。写入与撤回由点赞、评论、删除操作在同一个事务里触发，
 * 不记操作日志（它们是副作用，不是用户直接发起的操作）。
 */
@Mapper
public interface ShareNotificationMapper {

    /** 唯一键 (user_id, type, actor_id, share_id, comment_id)：重复触发时静默忽略 */
    @Insert("INSERT IGNORE INTO share_notification (user_id, type, actor_id, share_id, comment_id, is_read, created_at) "
            + "VALUES (#{userId}, #{type}, #{actorId}, #{shareId}, #{commentId}, 0, #{createdAt})")
    int insertIgnore(ShareNotification notification);

    String COLUMNS = "SELECT n.id, n.user_id AS userId, n.type, n.actor_id AS actorId, n.share_id AS shareId, "
            + "n.comment_id AS commentId, n.is_read AS isRead, n.created_at AS createdAt, "
            + "u.username AS actorUsername, u.nickname AS actorNickname, "
            + "s.type AS shareType, s.url AS shareUrl, s.title AS shareTitle, s.content AS shareContent, "
            + "c.content AS commentContent "
            + "FROM share_notification n "
            + "JOIN users u ON u.id = n.actor_id "
            + "LEFT JOIN share s ON s.id = n.share_id "
            + "LEFT JOIN share_comment c ON c.id = n.comment_id ";

    /** 某个用户的通知，新的在前 */
    @Select(COLUMNS + "WHERE n.user_id = #{userId} ORDER BY n.id DESC LIMIT #{limit} OFFSET #{offset}")
    List<ShareNotificationRow> selectByUser(@Param("userId") Long userId,
                                            @Param("offset") int offset,
                                            @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM share_notification WHERE user_id = #{userId}")
    long countByUser(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM share_notification WHERE user_id = #{userId} AND is_read = 0")
    long countUnread(@Param("userId") Long userId);

    @AutoLog(operateType = OperateTypeConstant.UPDATE, moduleName = ModuleNameConstant.SHARE)
    @Update("UPDATE share_notification SET is_read = 1 WHERE id = #{id} AND user_id = #{userId} AND is_read = 0")
    int markRead(@Param("id") Long id, @Param("userId") Long userId);

    @AutoLog(operateType = OperateTypeConstant.UPDATE, moduleName = ModuleNameConstant.SHARE)
    @Update("UPDATE share_notification SET is_read = 1 WHERE user_id = #{userId} AND is_read = 0")
    int markAllRead(@Param("userId") Long userId);

    /** 取消点赞后撤回"某人赞了你的分享" */
    @Delete("DELETE FROM share_notification WHERE type = 1 AND share_id = #{shareId} AND actor_id = #{actorId}")
    int deleteLike(@Param("shareId") Long shareId, @Param("actorId") Long actorId);

    /** 评论被删除后，它产生的通知一并删除 */
    @Delete("DELETE FROM share_notification WHERE comment_id = #{commentId}")
    int deleteByComment(@Param("commentId") Long commentId);

    /** 分享被删除后，与它相关的通知一并删除 */
    @Delete("DELETE FROM share_notification WHERE share_id = #{shareId}")
    int deleteByShare(@Param("shareId") Long shareId);
}
