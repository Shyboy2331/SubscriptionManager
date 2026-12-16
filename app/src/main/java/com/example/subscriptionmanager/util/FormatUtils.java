package com.example.subscriptionmanager.util;

import java.util.Locale;

/**
 * 金额展示格式统一工具（具体货币符号由 CurrencyManager 提供）。
 */
public final class FormatUtils {

    private FormatUtils() {
    }

    /** 用给定的货币符号格式化金额，负数符号放在货币符号之前。 */
    public static String amount(double value, String symbol) {
        String safeSymbol = symbol == null ? "" : symbol;
        String sign = value < 0 ? "-" : "";
        return String.format(Locale.CHINA, "%s%s%.2f", sign, safeSymbol, Math.abs(value));
    }

    public static String percent(double ratio) {
        return String.format(Locale.CHINA, "%.1f%%", ratio * 100.0);
    }

    public static String plainNumber(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.valueOf(Math.round(value));
        }
        return String.format(Locale.CHINA, "%.2f", value);
    }
}
