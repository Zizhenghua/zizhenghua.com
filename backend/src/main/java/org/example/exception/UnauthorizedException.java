package org.example.exception;

/**
 * 未登录 / 登录已失效异常
 *
 * 用途：
 *   替代原来的 throw new RuntimeException("请先登录")
 *
 * 为什么需要自定义异常：
 *   1. 用异常消息做控制流（if ("请先登录".equals(e.getMessage()))）不可靠
 *      —— 改文案就会破坏鉴权
 *   2. 类型匹配更明确，GlobalExceptionHandler 里用 @ExceptionHandler(UnauthorizedException.class)
 *   3. 未来可以扩展（如区分「未登录」和「登录过期」，加字段即可）
 *
 * HTTP 状态码：401
 * 是否告警：否（预期内的鉴权失败）
 */
public class UnauthorizedException extends RuntimeException {

    /** 默认消息 */
    private static final String DEFAULT_MESSAGE = "请先登录";

    public UnauthorizedException() {
        super(DEFAULT_MESSAGE);
    }

    public UnauthorizedException(String message) {
        super(message);
    }

    public UnauthorizedException(String message, Throwable cause) {
        super(message, cause);
    }
}