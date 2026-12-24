package com.example.aispringboot;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 应用启动类。
 * 这里显式扫描 mapper 包：以后新增 Mapper 接口即使忘了写 @Mapper 也能自动注册，
 * 避免再出现启动时 “No qualifying bean of type xxxMapper” 的问题。
 */
@SpringBootApplication
@MapperScan("com.example.aispringboot.mapper")
public class AiSpringbootApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiSpringbootApplication.class, args);
    }

}
