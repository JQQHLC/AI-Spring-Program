package com.example.aispringboot.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * 静态资源映射。
 * 上传的图片保存在项目目录下的 files/ 里，通过 /files/** 访问，
 * 例如 /files/bussiness/article/1730000000000.png。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    /** 本地上传文件的根目录（相对项目运行目录） */
    public static final String UPLOAD_ROOT = Paths.get("files").toAbsolutePath().normalize().toString();

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/files/**")
                .addResourceLocations("file:" + UPLOAD_ROOT + "/");
    }
}
