package com.createpen.fifteenhundun.module.share.pojo.DTO;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 发布分享。按类型区分必填项，由 Service 做跨字段校验：
 * type=1（链接）：url、content 必填，title/summary 可选；type=2（纯文字）：content 必填
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class SharePublishDTO {

    @NotNull(message = "请选择分享类型")
    @Min(value = 1, message = "分享类型不合法")
    @Max(value = 2, message = "分享类型不合法")
    private Integer type;

    @Size(max = 2048, message = "链接过长")
    private String url;

    @Size(max = 300, message = "标题最多 300 字")
    private String title;

    @Size(max = 500, message = "简介最多 500 字")
    private String summary;

    @Size(max = 2000, message = "内容最多 2000 字")
    private String content;

    /** 发布/编辑时携带的已上传媒体 token；编辑时不传表示不改动媒体 */
    @Size(max = 9, message = "每条分享最多上传 9 张图片")
    private List<String> mediaTokens;
}
