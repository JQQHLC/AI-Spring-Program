package com.example.aispringboot.dto.response;

import com.example.aispringboot.entity.SysFileInfo;
import lombok.Data;

/**
 * 文件上传返回结构。前端只需要 filePath 去拼图片地址。
 */
@Data
public class FileUploadResponseDTO {

    private Long id;

    private String originalName;

    /** 相对路径，例如 /files/bussiness/article/1730000000000.png */
    private String filePath;

    private Long fileSize;

    private String fileType;

    public static FileUploadResponseDTO from(SysFileInfo info) {
        FileUploadResponseDTO dto = new FileUploadResponseDTO();
        dto.setId(info.getId());
        dto.setOriginalName(info.getOriginalName());
        dto.setFilePath(info.getFilePath());
        dto.setFileSize(info.getFileSize());
        dto.setFileType(info.getFileType());
        return dto;
    }
}
