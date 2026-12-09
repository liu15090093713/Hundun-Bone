package com.createpen.fifteenhundun.module.share.mapper;

import com.createpen.fifteenhundun.common.anno.AutoLog;
import com.createpen.fifteenhundun.common.constant.ModuleNameConstant;
import com.createpen.fifteenhundun.common.constant.type.OperateTypeConstant;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareComment;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareCommentRow;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 分享评论。评论人与被回复人的名字通过 JOIN users 取得；用户被物理删除后，其评论不再返回
 */
@Mapper
public interface ShareCommentMapper {

    @AutoLog(operateType = OperateTypeConstant.INSERT, moduleName = ModuleNameConstant.SHARE)
    @Insert("INSERT INTO share_comment (share_id, user_id, parent_id, reply_to_user_id, content, status, created_at, updated_at) "
            + "VALUES (#{shareId}, #{userId}, #{parentId}, #{replyToUserId}, #{content}, #{status}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ShareComment comment);

    @AutoLog(operateType = OperateTypeConstant.UPDATE, moduleName = ModuleNameConstant.SHARE)
    @Update("UPDATE share_comment SET content = #{content}, updated_at = #{updatedAt} WHERE id = #{id} AND status = 1")
    int updateContent(@Param("id") Long id, @Param("content") String content, @Param("updatedAt") LocalDateTime updatedAt);

    /** 软删除：数据保留；下面还有回复的一级评论会显示为占位 */
    @AutoLog(operateType = OperateTypeConstant.DELETE, moduleName = ModuleNameConstant.SHARE)
    @Update("UPDATE share_comment SET status = 0, updated_at = #{now} WHERE id = #{id} AND status = 1")
    int softDelete(@Param("id") Long id, @Param("now") LocalDateTime now);

    String COLUMNS = "SELECT c.id, c.share_id AS shareId, c.user_id AS userId, c.parent_id AS parentId, "
            + "c.reply_to_user_id AS replyToUserId, c.content, c.status, c.created_at AS createdAt, c.updated_at AS updatedAt, "
            + "u.username AS authorUsername, u.nickname AS authorNickname, "
            + "r.username AS replyToUsername, r.nickname AS replyToNickname "
            + "FROM share_comment c JOIN users u ON u.id = c.user_id "
            + "LEFT JOIN users r ON r.id = c.reply_to_user_id ";

    /** 某条分享下的全部评论（含已删除，由服务层决定哪些不展示），按时间正序 */
    @Select(COLUMNS + "WHERE c.share_id = #{shareId} ORDER BY c.created_at ASC, c.id ASC")
    List<ShareCommentRow> selectByShareId(@Param("shareId") Long shareId);

    @Select(COLUMNS + "WHERE c.id = #{id}")
    ShareCommentRow selectById(@Param("id") Long id);

    /** 未删除的评论数（含回复），用于时间流上的"评论 N" */
    @Select("SELECT COUNT(*) FROM share_comment WHERE share_id = #{shareId} AND status = 1")
    int countByShareId(@Param("shareId") Long shareId);
}
