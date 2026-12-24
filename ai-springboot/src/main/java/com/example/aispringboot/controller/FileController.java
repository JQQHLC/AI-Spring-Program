package com.example.aispringboot.controller;

import com.example.aispringboot.common.Result;
import com.example.aispringboot.dto.response.FileUploadResponseDTO;
import com.example.aispringboot.service.FileStorageService;
import com.example.aispringboot.util.JwtTokenUtil;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传接口。目前只用于文章封面。
 */
@RestController
@RequestMapping("/api/file")
public class FileController {

    @Resource
    private FileStorageService fileStorageService;

    /**
     * 上传文件。
     * 前端 ArticleDialog.vue 提交三个额外字段：businessType=ARTICLE、businessId、businessField=cover。
     */
    @PostMapping("/upload")
    public Result<FileUploadResponseDTO> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) String businessType,
            @RequestParam(required = false) String businessId,
            @RequestParam(required = false) String businessField) {

        Long userId = JwtTokenUtil.requireCurrentUserId();
        return Result.ok(fileStorageService.store(file, businessType, businessId, businessField, userId));
    }
}
