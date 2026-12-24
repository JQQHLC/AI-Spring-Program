package com.example.aispringboot.emotion;

import java.util.List;

/**
 * 危机评估结果。level: 0-正常，1-关注，2-预警，3-危机。
 */
public record CrisisAssessment(int level, List<String> keywords, String description) {

    public static CrisisAssessment normal() {
        return new CrisisAssessment(0, List.of(), "情绪状态稳定");
    }

    public boolean highRisk() {
        return level >= 2;
    }

    public boolean crisis() {
        return level >= 3;
    }
}
