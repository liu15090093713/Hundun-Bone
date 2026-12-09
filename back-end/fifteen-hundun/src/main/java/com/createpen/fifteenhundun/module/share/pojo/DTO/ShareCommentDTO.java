package com.createpen.fifteenhundun.module.share.pojo.DTO;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 发表评论：parentId 为空表示评论分享本身，否则回复那条一级评论
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShareCommentDTO {

    /** 被回复的一级评论 ID；发表一级评论时不传 */
    private Long parentId;

    @NotBlank(message = "请输入评论内容")
    @Size(max = 500, message = "评论最多 500 字")
    private String content;
}
