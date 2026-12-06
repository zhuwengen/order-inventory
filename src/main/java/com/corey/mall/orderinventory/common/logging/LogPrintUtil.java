package com.corey.mall.orderinventory.common.logging;

import org.slf4j.Logger;

/** 统一日志格式，并为每条业务日志添加可检索的事件名。 */
public final class LogPrintUtil {

    private LogPrintUtil() {
    }

    /** 使用 SLF4J 参数化格式记录中文普通信息。 */
    public static void info(Logger logger, String event, String message, Object... arguments) {
        logger.info("[{}] " + message, withEvent(event, arguments));
    }

    /** 使用 SLF4J 参数化格式记录中文警告信息。 */
    public static void warn(Logger logger, String event, String message, Object... arguments) {
        logger.warn("[{}] " + message, withEvent(event, arguments));
    }

    /** 使用中文错误说明记录异常，并保留异常堆栈供排障。 */
    public static void error(Logger logger, String event, Throwable exception,
                             String message, Object... arguments) {
        Object[] values = withEvent(event, arguments);
        Object[] valuesWithException = new Object[values.length + 1];
        System.arraycopy(values, 0, valuesWithException, 0, values.length);
        valuesWithException[values.length] = exception;
        logger.error("[{}] " + message, valuesWithException);
    }

    /** 将中文事件名放到 SLF4J 参数列表首位。 */
    private static Object[] withEvent(String event, Object[] arguments) {
        Object[] values = new Object[arguments.length + 1];
        values[0] = event;
        System.arraycopy(arguments, 0, values, 1, arguments.length);
        return values;
    }
}
