package com.example.aispringboot.common;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.List;

/**
 * 手写分页。
 * MyBatis-Plus 3.5.9 之后 PaginationInnerInterceptor 被拆到 mybatis-plus-jsqlparser 里，
 * 为了不额外引入依赖，这里用「查全量 + 内存截取」的方式做分页（课程项目数据量很小）。
 */
public final class PageUtil {

    private PageUtil() {
    }

    public static <T> IPage<T> slice(List<T> all, long current, long size) {
        long safeSize = size <= 0 ? 10 : size;
        long safeCurrent = current <= 0 ? 1 : current;

        Page<T> page = new Page<>(safeCurrent, safeSize);
        page.setTotal(all.size());

        int from = (int) Math.min((safeCurrent - 1) * safeSize, all.size());
        int to = (int) Math.min(from + safeSize, all.size());
        page.setRecords(all.subList(from, to));
        return page;
    }
}
