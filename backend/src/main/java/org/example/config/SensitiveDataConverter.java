package org.example.config;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

import java.util.regex.Pattern;

/**
 * Logback 自定义 Converter：对日志消息脱敏
 * 使用方式：在 logback-spring.xml 里把 %msg 替换为 %maskedMsg
 */
public class SensitiveDataConverter extends ClassicConverter {

    /** 手机号：11 位，保留前 3 后 4 */
    private static final Pattern PHONE = Pattern.compile("(1[3-9]\\d)\\d{4}(\\d{4})");

    /** JSON 里的密码字段 */
    private static final Pattern PASSWORD_JSON = Pattern.compile(
            "(\"(?:password|oldPassword|newPassword|pwd)\"\\s*:\\s*\")[^\"]*(\")",
            Pattern.CASE_INSENSITIVE
    );

    /** 表单里的密码（password=xxx） */
    private static final Pattern PASSWORD_FORM = Pattern.compile(
            "((?:password|oldPassword|newPassword|pwd)=)[^&\\s]+",
            Pattern.CASE_INSENSITIVE
    );

    /** 身份证：18 位，保留前 6 后 4 */
    private static final Pattern ID_CARD = Pattern.compile(
            "(\\d{6})\\d{8}(\\d{3}[0-9Xx])"
    );

    /** 银行卡：16-19 位，保留前 4 后 4 */
    private static final Pattern BANK_CARD = Pattern.compile(
            "(\\d{4})\\d{8,11}(\\d{4})"
    );

    /** JWT：eyJ 开头，保留前 10 字符 */
    private static final Pattern JWT = Pattern.compile(
            "(eyJ[A-Za-z0-9_-]{7})[A-Za-z0-9_.-]+"
    );

    /** 邮箱：保留前 2 和后缀 */
    private static final Pattern EMAIL = Pattern.compile(
            "([A-Za-z0-9]{2})[A-Za-z0-9._%+-]*(@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})"
    );

    @Override
    public String convert(ILoggingEvent event) {
        String message = event.getFormattedMessage();
        if (message == null || message.isEmpty()) return message;

        message = PHONE.matcher(message).replaceAll("$1****$2");
        message = PASSWORD_JSON.matcher(message).replaceAll("$1****$2");
        message = PASSWORD_FORM.matcher(message).replaceAll("$1****");
        message = ID_CARD.matcher(message).replaceAll("$1********$2");
        message = BANK_CARD.matcher(message).replaceAll("$1 **** **** $2");
        message = JWT.matcher(message).replaceAll("$1****");
        message = EMAIL.matcher(message).replaceAll("$1***$2");

        return message;
    }
}