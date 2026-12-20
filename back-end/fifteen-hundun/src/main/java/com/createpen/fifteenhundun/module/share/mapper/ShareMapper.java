package com.createpen.fifteenhundun.module.share.mapper;

import com.createpen.fifteenhundun.common.anno.AutoFillTime;
import com.createpen.fifteenhundun.common.anno.AutoLog;
import com.createpen.fifteenhundun.common.constant.ModuleNameConstant;
import com.createpen.fifteenhundun.common.constant.type.OperateTypeConstant;
import com.createpen.fifteenhundun.common.enums.AutoFillTimeType;
import com.createpen.fifteenhundun.module.share.pojo.Entity.Share;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 分享表。SQL 写在 ShareMapper.xml；点赞/收藏见 {@link ShareReactionMapper}
 */
@Mapper
public interface ShareMapper {

    @AutoFillTime(AutoFillTimeType.INSERT)
    @AutoLog(operateType = OperateTypeConstant.INSERT, moduleName = ModuleNameConstant.SHARE)
    void insertShare(Share share);

    /** 作者修改内容（标题、简介、正文、链接）。不能改类型与作者 */
    @AutoFillTime(AutoFillTimeType.UPDATE)
    @AutoLog(operateType = OperateTypeConstant.UPDATE, moduleName = ModuleNameConstant.SHARE)
    int updateShareContent(Share share);

    /** 软删除：正常状态 → 已删除（删除时间由 Service 传入，参数里没有实体，不能用 @AutoFillTime） */
    @AutoLog(operateType = OperateTypeConstant.DELETE, moduleName = ModuleNameConstant.SHARE)
    int softDelete(@Param("id") Long id, @Param("deletedBy") Long deletedBy, @Param("deletedAt") LocalDateTime deletedAt);

    /** 管理员恢复已删除的分享 */
    @AutoLog(operateType = OperateTypeConstant.UPDATE, moduleName = ModuleNameConstant.SHARE)
    int restore(@Param("id") Long id);

    /** 按主键读取，不区分状态，由 Service 判断是否已删除 */
    ShareRow selectRowById(@Param("id") Long id);

    /**
     * 时间流 / 个人分享页 / 已删除列表共用的查询
     *
     * @param userId 为 null 时不过滤作者
     */
    List<ShareRow> selectRows(@Param("status") int status,
                              @Param("userId") Long userId,
                              @Param("offset") int offset,
                              @Param("size") int size);

    long countByStatus(@Param("status") int status, @Param("userId") Long userId);

    /** 当前用户收藏的分享（按收藏时间倒序） */
    List<ShareRow> selectFavoriteRows(@Param("userId") Long userId,
                                      @Param("offset") int offset,
                                      @Param("size") int size);

    long countFavorites(@Param("userId") Long userId);

    /** 同一链接最近的一条正常分享，用于"之前分享过"提示 */
    ShareRow selectLatestRowByUrl(@Param("url") String url);

    /** 批量读取，用于校验点赞/收藏的目标是否存在 */
    List<ShareRow> selectRowsByIds(@Param("ids") List<Long> ids);

    /**
     * 搜索正常的分享：每个关键词都要在标题、简介、正文、链接或作者的用户名、昵称里出现
     *
     * @param patterns 已转义并加上 % 的 LIKE 匹配串，如 %项目%
     */
    List<ShareRow> selectSearchRows(@Param("patterns") List<String> patterns,
                                    @Param("offset") int offset,
                                    @Param("size") int size);

    /** 搜索结果的总数，条件与 {@link #selectSearchRows} 相同 */
    long countSearch(@Param("patterns") List<String> patterns);
}
