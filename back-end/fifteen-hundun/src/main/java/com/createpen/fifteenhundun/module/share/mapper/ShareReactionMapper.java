package com.createpen.fifteenhundun.module.share.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 点赞与收藏。两张表结构相同，主键 (share_id, user_id) 保证每人每条只能有一条记录；
 * 计数写在 share.like_count 上，调用方需在同一事务内保证"记录"与"计数"一致
 */
@Mapper
public interface ShareReactionMapper {

    // ---------- 点赞 ----------

    /** @return 1 表示新增成功；0 表示之前已点过（主键冲突被忽略） */
    @Insert("INSERT IGNORE INTO share_like (share_id, user_id, created_at) VALUES (#{shareId}, #{userId}, #{now})")
    int insertLike(@Param("shareId") Long shareId, @Param("userId") Long userId, @Param("now") LocalDateTime now);

    /** @return 1 表示取消成功；0 表示本来就没有点过 */
    @Delete("DELETE FROM share_like WHERE share_id = #{shareId} AND user_id = #{userId}")
    int deleteLike(@Param("shareId") Long shareId, @Param("userId") Long userId);

    /** 计数不会减到负数：以 share_like 里的真实记录为准 */
    @Update("UPDATE share SET like_count = GREATEST(0, like_count + #{delta}) WHERE id = #{shareId}")
    int changeLikeCount(@Param("shareId") Long shareId, @Param("delta") int delta);

    @Select("<script>SELECT share_id FROM share_like WHERE user_id = #{userId} AND share_id IN "
            + "<foreach collection='shareIds' item='item' open='(' separator=',' close=')'>#{item}</foreach></script>")
    List<Long> selectLikedShareIds(@Param("userId") Long userId, @Param("shareIds") List<Long> shareIds);

    // ---------- 收藏 ----------

    @Insert("INSERT IGNORE INTO share_favorite (share_id, user_id, created_at) VALUES (#{shareId}, #{userId}, #{now})")
    int insertFavorite(@Param("shareId") Long shareId, @Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Delete("DELETE FROM share_favorite WHERE share_id = #{shareId} AND user_id = #{userId}")
    int deleteFavorite(@Param("shareId") Long shareId, @Param("userId") Long userId);

    @Select("<script>SELECT share_id FROM share_favorite WHERE user_id = #{userId} AND share_id IN "
            + "<foreach collection='shareIds' item='item' open='(' separator=',' close=')'>#{item}</foreach></script>")
    List<Long> selectFavoriteShareIds(@Param("userId") Long userId, @Param("shareIds") List<Long> shareIds);

    @Select("SELECT COUNT(*) FROM share_favorite WHERE share_id = #{shareId} AND user_id = #{userId}")
    int countFavorite(@Param("shareId") Long shareId, @Param("userId") Long userId);
}
