package com.example.aispringboot.controller;

import com.example.aispringboot.common.Result;
import com.example.aispringboot.service.WeeklyReportService;
import com.example.aispringboot.util.JwtTokenUtil;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 情绪周报：调用 Python 的 LangGraph 工作流。
 */
@RestController
@RequestMapping("/api/report")
public class WeeklyReportController {

    @Resource
    private WeeklyReportService weeklyReportService;

    @GetMapping("/weekly")
    public Result<Map<String, Object>> weekly(@RequestParam(defaultValue = "14") int days) {
        Long userId = JwtTokenUtil.requireCurrentUserId();
        return Result.ok(weeklyReportService.generate(userId, days));
    }
}
