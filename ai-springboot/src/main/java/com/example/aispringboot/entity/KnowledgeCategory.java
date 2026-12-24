package com.example.aispringboot.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 知识文章分类实体，对应表 knowledge_category。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("knowledge_category")
public class KnowledgeCategory {

    /** 分类ID */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 父分类ID，0 表示顶级分类 */
    @TableField("parent_id")
    private Long parentId;

    /** 分类名称 */
    @TableField("category_name")
    private String categoryName;

    /** 分类代码 */
    @TableField("category_code")
    private String categoryCode;

    /** 分类描述 */
    private String description;

    /** 排序 */
    @TableField("sort_order")
    private Integer sortOrder;

    /** 状态 0:禁用 1:启用 */
    private Integer status;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;
}
