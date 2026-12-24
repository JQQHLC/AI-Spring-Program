package com.example.aispringboot.service;

import com.example.aispringboot.config.WebMvcConfig;
import com.example.aispringboot.dto.response.FileUploadResponseDTO;
import com.example.aispringboot.entity.SysFileInfo;
import com.example.aispringboot.exception.BusinessException;
import com.example.aispringboot.mapper.SysFileInfoMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;

/**
 * 文件上传业务逻辑：把文件落到 files/ 目录，并往 sys_file_info 记一条。
 */
@Service
public class FileStorageService {

    /** 允许上传的图片后缀 */
    private static final Set<String> IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp", "bmp");

    @Resource
    private SysFileInfoMapper sysFileInfoMapper;

    /**
     * 保存上传文件。
     *
     * @param businessType  业务类型，例如 ARTICLE
     * @param businessId    业务对象ID
     * @param businessField 业务字段名，例如 cover
     * @param uploadUserId  上传人ID
     */
    public FileUploadResponseDTO store(MultipartFile file, String businessType, String businessId,
                                       String businessField, Long uploadUserId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("上传文件不能为空");
        }

        String originalName = StringUtils.hasText(file.getOriginalFilename())
                ? file.getOriginalFilename()
                : "unnamed";
        String extension = getExtension(originalName);
        if (extension == null || !IMAGE_EXTENSIONS.contains(extension)) {
            throw new BusinessException("只支持上传 jpg/png/gif/webp/bmp 格式的图片");
        }

        String typeDir = "bussiness/" + (StringUtils.hasText(businessType)
                ? businessType.toLowerCase(Locale.ROOT)
                : "common");
        String storedName = System.currentTimeMillis() + "." + extension;

        Path targetDir = Paths.get(WebMvcConfig.UPLOAD_ROOT, typeDir);
        Path target = targetDir.resolve(storedName);
        try {
            Files.createDirectories(targetDir);
            file.transferTo(target);
        } catch (IOException e) {
            throw new BusinessException("文件保存失败：" + e.getMessage());
        }

        // 存进数据库的路径统一用正斜杠，方便浏览器直接访问
        String filePath = "/files/" + typeDir + "/" + storedName;

        SysFileInfo info = SysFileInfo.builder()
                .originalName(originalName)
                .filePath(filePath)
                .fileSize(file.getSize())
                .fileType("IMG")
                .businessType(businessType)
                .businessId(businessId)
                .businessField(businessField)
                .uploadUserId(uploadUserId)
                .isTemp(0)
                .status(1)
                .createTime(LocalDateTime.now())
                .build();
        sysFileInfoMapper.insert(info);

        return FileUploadResponseDTO.from(info);
    }

    private String getExtension(String fileName) {
        int index = fileName.lastIndexOf('.');
        if (index < 0 || index == fileName.length() - 1) {
            return null;
        }
        return fileName.substring(index + 1).toLowerCase(Locale.ROOT);
    }
}
