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
 * 系统文件信息实体，对应表 sys_file_info。
 * 注意这张表的时间字段叫 create_time，与其他表的 created_at 不同。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("sys_file_info")
public class SysFileInfo {

    /** 文件ID */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 原始文件名 */
    @TableField("original_name")
    private String originalName;

    /** 文件访问路径，例如 /files/bussiness/article/1730000000000.png */
    @TableField("file_path")
    private String filePath;

    /** 文件大小(字节) */
    @TableField("file_size")
    private Long fileSize;

    /** 文件类型 IMG/PDF/... */
    @TableField("file_type")
    private String fileType;

    /** 业务类型，例如 ARTICLE */
    @TableField("business_type")
    private String businessType;

    /** 业务对象ID */
    @TableField("business_id")
    private String businessId;

    /** 业务字段名，例如 cover */
    @TableField("business_field")
    private String businessField;

    /** 上传用户ID */
    @TableField("upload_user_id")
    private Long uploadUserId;

    /** 是否临时文件 */
    @TableField("is_temp")
    private Integer isTemp;

    /** 状态 0:删除 1:正常 */
    private Integer status;

    /** 创建时间 */
    @TableField("create_time")
    private LocalDateTime createTime;

    /** 过期时间 */
    @TableField("expire_time")
    private LocalDateTime expireTime;
}
