package com.createpen.fifteenhundun.module.share.mapper;

import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareMedia;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 分享媒体表。文件存在磁盘，这里只存元数据与归属
 */
@Mapper
public interface ShareMediaMapper {

    @Insert("INSERT INTO share_media (share_id, user_id, type, token, content_type, file_size, width, height, sort_order, created_at) "
            + "VALUES (#{shareId}, #{userId}, #{type}, #{token}, #{contentType}, #{fileSize}, #{width}, #{height}, #{sortOrder}, #{createdAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(ShareMedia media);

    @Select("SELECT * FROM share_media WHERE token = #{token}")
    ShareMedia selectByToken(@Param("token") String token);

    @Select("<script>SELECT * FROM share_media WHERE token IN "
            + "<foreach collection='tokens' item='token' open='(' separator=',' close=')'>#{token}</foreach>"
            + "</script>")
    List<ShareMedia> selectByTokens(@Param("tokens") List<String> tokens);

    @Select("SELECT * FROM share_media WHERE share_id = #{shareId} ORDER BY sort_order, id")
    List<ShareMedia> selectByShareId(@Param("shareId") Long shareId);

    @Select("<script>SELECT * FROM share_media WHERE share_id IN "
            + "<foreach collection='shareIds' item='id' open='(' separator=',' close=')'>#{id}</foreach> "
            + "ORDER BY share_id, sort_order, id</script>")
    List<ShareMedia> selectByShareIds(@Param("shareIds") List<Long> shareIds);

    /** 把刚上传（未发布）的媒体绑定到分享；只有未发布的记录能被绑定，防止同一条被重复使用 */
    @Update("UPDATE share_media SET share_id = #{shareId}, sort_order = #{sortOrder} "
            + "WHERE id = #{id} AND user_id = #{userId} AND share_id IS NULL")
    int bindNew(@Param("id") Long id, @Param("shareId") Long shareId,
                @Param("userId") Long userId, @Param("sortOrder") int sortOrder);

    /** 调整已属于该分享的媒体顺序 */
    @Update("UPDATE share_media SET sort_order = #{sortOrder} WHERE id = #{id} AND share_id = #{shareId}")
    int updateSortOrder(@Param("id") Long id, @Param("shareId") Long shareId, @Param("sortOrder") int sortOrder);

    @Delete("DELETE FROM share_media WHERE id = #{id}")
    int deleteById(@Param("id") Long id);

    @Delete("DELETE FROM share_media WHERE id = #{id} AND share_id IS NULL")
    int deleteUnboundById(@Param("id") Long id);

    @Select("SELECT * FROM share_media WHERE share_id IS NULL AND created_at < #{before} ORDER BY id")
    List<ShareMedia> selectExpiredUnbound(@Param("before") LocalDateTime before);
}
