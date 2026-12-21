package com.cclinux.framework.exception;

import com.cclinux.framework.constants.AppCode;
import com.cclinux.framework.core.domain.ApiResult;
import org.apache.ibatis.javassist.NotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.validation.BindException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

//@RestControllerAdvice(basePackages = "com.cclinux.projects")
@RestControllerAdvice
public class AppExceptionHandler {
    protected final Logger logger = LoggerFactory.getLogger(getClass());

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, MethodArgumentNotValidException.class, BindException.class})
    public ApiResult handleInvalidInput(Exception e) {
        return ApiResult.error(AppCode.ERROR_DATA, "填写内容不完整或格式不正确，请检查日期、时段、人数等信息后重新提交。");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ApiResult handleOversizedUpload(MaxUploadSizeExceededException e) {
        return ApiResult.error(AppCode.ERROR_DATA, "图片过大，请压缩至 5 MB 以内后重新上传。");
    }

    /**
     * 自定义异常
     */
    @ExceptionHandler(AppException.class)
    public ApiResult handleAppException(AppException e) {
        ApiResult result = new ApiResult();
        result.put("code", e.getCode());
        result.put("msg", e.getMessage());
        result.put("data", null);

        return result;
    }

    /**
     * 拦截未知的运行时异常
     */
    @ExceptionHandler(org.springframework.dao.DuplicateKeyException.class)
    public ApiResult handleDuplicate(org.springframework.dao.DuplicateKeyException e) {
        String message = e.getMostSpecificCause().getMessage();
        return ApiResult.error(AppCode.ERROR_DATA, message != null && message.contains("uk_active_venue_title")
                ? "已有同名启用场地，请编辑原场地或使用不同名称。" : "该记录已存在，请刷新后重试。");
    }

    @ExceptionHandler(RuntimeException.class)
    public Object handleRuntimeException(RuntimeException e) {
        logger.error("运行时异常:", e);
        return ApiResult.error(AppCode.ERROR_SVR, "服务运行异常，请稍后再试");
    }


    @ExceptionHandler(Exception.class)
    public ApiResult handleOtherException(Exception e) {
        logger.error("未知异常:", e);
        return ApiResult.error(AppCode.ERROR_SVR, "服务暂时不可用，请稍后重试；持续失败可联系管理员。");
    }


    @ExceptionHandler(NotFoundException.class)
    public ApiResult handleNotFoundException(NotFoundException e) {

        logger.error("页面未找到:", e);
        return ApiResult.error(AppCode.ERROR_DATA, "未找到所需内容，请返回列表刷新后重新选择。");
    }

}
