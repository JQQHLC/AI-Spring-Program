package com.example.aispringboot.common;

import com.example.aispringboot.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHander {
    //参数校验异常处理
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<String> handleMethodArgumentNotValidException(MethodArgumentNotValidException e){
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining(","));
        return Result.error(ResultCode.PARAM_ERROR.getCode(), ResultCode.PARAM_ERROR.getMessage(),message);

    }
    //处理业务异常
    @ExceptionHandler(BusinessException.class)
    //处理方法
    public Result<?> handleBusinessException(BusinessException e){
       //如果异常携带额外的数据
        if(e.getData() != null){
            return Result.error(e.getCode(), e.getMessage(), e.getData());
        }
        return Result.error(e.getCode(), e.getMessage(), null);
    }

    /**
     * 数据库唯一键冲突：不要把 SQL 和表结构抛给前端，只给一句可操作的提示。
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public Result<String> handleDataIntegrityViolation(DataIntegrityViolationException e) {
        log.warn("数据唯一性冲突：{}", e.getMostSpecificCause().getMessage());
        return Result.error(ResultCode.BUSINESS_ERROR.getCode(),
                "用户名、邮箱或手机号已存在，请更换后重试", null);
    }

    /**
     * 兜底异常处理。
     * 不做兜底的话，未预料到的异常会返回 Tomcat 的 HTML 错误页，
     * 前端 axios 解析不到 code 字段，只能弹一个莫名其妙的“网络异常”。
     */
    @ExceptionHandler(Exception.class)
    public Result<String> handleException(Exception e){
        log.error("接口处理失败", e);
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return Result.error(ResultCode.SYSTEM_ERROR.getCode(), ResultCode.SYSTEM_ERROR.getMessage(), message);
    }

}
