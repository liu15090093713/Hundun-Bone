package com.createpen.fifteenhundun.module.user.mapper;

import com.createpen.fifteenhundun.module.user.pojo.Entity.UserAvatar;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 头像图片。按用户 ID 只保留一张；地址按随机 token 查询（不需要登录）
 */
@Mapper
public interface UserAvatarMapper {

    @Select("SELECT user_id AS userId, token, content_type AS contentType, data, updated_at AS updatedAt "
            + "FROM user_avatar WHERE token = #{token}")
    UserAvatar selectByToken(@Param("token") String token);

    @Select("SELECT token FROM user_avatar WHERE user_id = #{userId}")
    String selectTokenByUserId(@Param("userId") Long userId);

    @Delete("DELETE FROM user_avatar WHERE user_id = #{userId}")
    int deleteByUserId(@Param("userId") Long userId);

    /** 重新上传时直接覆盖：旧地址随之失效 */
    @Insert("INSERT INTO user_avatar (user_id, token, content_type, data, updated_at) "
            + "VALUES (#{userId}, #{token}, #{contentType}, #{data}, #{updatedAt}) "
            + "ON DUPLICATE KEY UPDATE token = #{token}, content_type = #{contentType}, data = #{data}, updated_at = #{updatedAt}")
    int upsert(UserAvatar avatar);
}
