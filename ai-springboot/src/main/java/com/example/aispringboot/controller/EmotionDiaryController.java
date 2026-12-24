package com.example.aispringboot.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.aispringboot.common.Result;
import com.example.aispringboot.dto.command.EmotionDiaryCreateDTO;
import com.example.aispringboot.dto.response.EmotionDiaryResponseDTO;
import com.example.aispringboot.service.EmotionDiaryService;
import com.example.aispringboot.util.JwtTokenUtil;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.Objects;

/**
 * 情绪日记接口。
 */
@RestController
@RequestMapping("/api/emotion-diary")
public class EmotionDiaryController {

    @Resource
    private EmotionDiaryService emotionDiaryService;

    /**
     * 提交情绪日记（用户端）。
     * 同一用户同一天重复提交会变成更新，不会插入第二条。
     */
    @PostMapping
    public Result<EmotionDiaryResponseDTO> add(@Valid @RequestBody EmotionDiaryCreateDTO dto) {
        Long userId = JwtTokenUtil.requireCurrentUserId();
        return Result.ok(emotionDiaryService.saveOrUpdate(userId, dto));
    }

    /**
     * 后台分页查询。
     * 前端查询条件里有个笔误参数 moodScreRange，这里两个名字都接一下。
     */
    @GetMapping("/admin/page")
    public Result<IPage<EmotionDiaryResponseDTO>> adminPage(
            @RequestParam(required = false) Long current,
            @RequestParam(required = false) Long currentPage,
            @RequestParam(defaultValue = "10") Long size,
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String moodScoreRange,
            @RequestParam(required = false) String moodScreRange) {

        JwtTokenUtil.requireAdmin();

        long pageNum = firstNonNull(current, currentPage, 1L);
        String range = moodScoreRange != null ? moodScoreRange : moodScreRange;
        return Result.ok(emotionDiaryService.page(pageNum, size, userId, range));
    }

    /**
     * 后台删除日记。
     */
    @DeleteMapping("/admin/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        JwtTokenUtil.requireAdmin();
        emotionDiaryService.deleteById(id);
        return Result.ok();
    }

    private long firstNonNull(Long... values) {
        for (Long value : values) {
            if (Objects.nonNull(value)) {
                return value;
            }
        }
        return 1L;
    }
}
