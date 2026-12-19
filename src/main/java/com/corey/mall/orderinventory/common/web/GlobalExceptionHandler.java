package com.corey.mall.orderinventory.common.web;

import com.corey.mall.orderinventory.common.error.ApiErrorResponse;
import com.corey.mall.orderinventory.common.error.BusinessErrorCode;
import com.corey.mall.orderinventory.common.logging.LogPrintUtil;
import com.corey.mall.orderinventory.order.exception.IdempotencyKeyConflictException;
import com.corey.mall.orderinventory.order.exception.InsufficientStockException;
import com.corey.mall.orderinventory.order.exception.OrderCancellationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 库存不足是可预期的业务冲突，返回稳定错误码而非依赖可能变更的异常文本。
     */
    @ExceptionHandler(InsufficientStockException.class)
    public ResponseEntity<ApiErrorResponse> handleInsufficientStock(InsufficientStockException exception) {
        BusinessErrorCode errorCode = BusinessErrorCode.INSUFFICIENT_STOCK;
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiErrorResponse(errorCode.getCode(), errorCode.getDefaultMessage()));
    }

    /** 同键异参返回独立的冲突码，便于调用方停止重试并检查请求。 */
    @ExceptionHandler(IdempotencyKeyConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleIdempotencyKeyConflict(IdempotencyKeyConflictException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiErrorResponse(BusinessErrorCode.IDEMPOTENCY_KEY_CONFLICT.getCode(), exception.getMessage()));
    }

    /** 将订单取消失败转换为稳定错误码和中文提示。 */
    @ExceptionHandler(OrderCancellationException.class)
    public ResponseEntity<ApiErrorResponse> handleOrderCancellation(OrderCancellationException exception) {
        return ResponseEntity.status(exception.getHttpStatus())
                .body(new ApiErrorResponse(exception.getErrorCode(), exception.getMessage()));
    }

    /** 将请求字段校验失败转换为统一的中文错误响应。 */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidRequest(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse("请求参数不合法");
        return ResponseEntity.badRequest().body(new ApiErrorResponse("INVALID_REQUEST", message));
    }

    /** 将无法解析的请求体转换为中文错误提示。 */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableRequest(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest()
                .body(new ApiErrorResponse("INVALID_REQUEST", "请求参数格式错误"));
    }

    /** 将未匹配到控制器或静态资源的路径作为中文 404 响应。 */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNoResource(NoResourceFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ApiErrorResponse("NOT_FOUND", "请求路径不存在"));
    }

    /** 隐藏内部异常细节，以中文提示响应，并在服务端记录异常堆栈。 */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpectedException(Exception exception) {
        LogPrintUtil.error(log, "请求处理-未预期异常", exception, "请求处理失败");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiErrorResponse("INTERNAL_ERROR", "系统处理失败，请稍后重试"));
    }
}
