package com.example.aispringboot.controller;

import com.example.aispringboot.common.Result;
import com.example.aispringboot.dto.response.AnalyticsOverviewResponseDTO;
import com.example.aispringboot.service.AnalyticsService;
import com.example.aispringboot.util.JwtTokenUtil;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台数据看板接口。
 */
@RestController
@RequestMapping("/api/data-analytics")
public class DataAnalyticsController {

    @Resource
    private AnalyticsService analyticsService;

    /**
     * 看板总览：顶部统计卡片 + 三张趋势图的数据。
     */
    @GetMapping("/overview")
    public Result<AnalyticsOverviewResponseDTO> overview() {
        JwtTokenUtil.requireAdmin();
        return Result.ok(analyticsService.overview());
    }
}
