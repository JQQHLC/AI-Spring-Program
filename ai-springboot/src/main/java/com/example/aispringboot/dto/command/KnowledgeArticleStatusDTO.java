package com.example.aispringboot.dto.command;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 修改文章状态（发布/下线）的请求参数。
 */
@Data
public class KnowledgeArticleStatusDTO {

    /** 状态 0:草稿 1:已发布 2:已下线 */
    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态只能是0、1、2")
    @Max(value = 2, message = "状态只能是0、1、2")
    private Integer status;
}
