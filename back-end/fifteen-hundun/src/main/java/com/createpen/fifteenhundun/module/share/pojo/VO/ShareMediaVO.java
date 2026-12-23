package com.createpen.fifteenhundun.module.share.pojo.VO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 返回给前端的媒体信息。url 可以直接放进 img / video / a 标签
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ShareMediaVO {

    private String token;
    /** 可直接访问的地址：/api/media/{token} */
    private String url;
    /** 1-图片 2-视频 */
    private Integer type;
    private String contentType;
    private Long size;
    /** 图片宽高（视频为空） */
    private Integer width;
    private Integer height;
}
