package com.example.subscriptionmanager.util;

import com.example.subscriptionmanager.model.Subscription;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * 订阅周期与费用计算。
 *
 * 核心规则：
 * 1. 月付/季付/半年付/年付按自然月推进，月底（如 1 月 31 日）与闰年（2 月 29 日）会被钳制到目标月份的最后一天；
 *    续费推进时以开始日期的“日”作为锚点，避免 1/31 -> 2/28 -> 3/28 这种日期漂移。
 * 2. 自定义周期按固定天数推进。
 * 3. 月均费用：月付=价格；季付=价格/3；半年付=价格/6；年付=价格/12；自定义=价格/周期天数*30.4375。
 * 4. 年度费用 = 月均费用 * 12。
 */
public final class SubscriptionCalculator {

    /** 平均每月天数：365.25 / 12。 */
    public static final double DAYS_PER_MONTH = 30.4375;
    /** 平均每年天数。 */
    public static final double DAYS_PER_YEAR = 365.25;

    private SubscriptionCalculator() {
    }

    /**
     * 根据周期类型返回自然月步长；自定义周期或未知类型返回 0。
     */
    public static int monthStep(String cycleType) {
        if (cycleType == null) {
            return 0;
        }
        switch (cycleType) {
            case Subscription.CYCLE_MONTHLY:
                return 1;
            case Subscription.CYCLE_QUARTERLY:
                return 3;
            case Subscription.CYCLE_HALF_YEARLY:
                return 6;
            case Subscription.CYCLE_YEARLY:
                return 12;
            default:
                return 0;
        }
    }

    public static boolean isCustomCycle(String cycleType) {
        return Subscription.CYCLE_CUSTOM.equals(cycleType);
    }

    /**
     * 首次添加订阅时，根据开始日期计算当前周期的到期日期。
     */
    public static LocalDate calculateInitialEndDate(LocalDate startDate, String cycleType, int cycleValue) {
        if (startDate == null) {
            return null;
        }
        return advanceFrom(startDate, startDate, cycleType, cycleValue);
    }

    /**
     * 从给定的当前到期日期推进一个订阅周期。
     *
     * @param currentEnd 当前周期到期日期
     * @param startDate  订阅开始日期，用于保持“日”锚点（如每月 31 日）
     */
    public static LocalDate advanceCycle(LocalDate currentEnd, LocalDate startDate,
                                         String cycleType, int cycleValue) {
        if (currentEnd == null) {
            return null;
        }
        return advanceFrom(currentEnd, startDate, cycleType, cycleValue);
    }

    private static LocalDate advanceFrom(LocalDate base, LocalDate anchorDate,
                                         String cycleType, int cycleValue) {
        int months = monthStep(cycleType);
        if (months > 0) {
            LocalDate target = base.plusMonths(months);
            int anchorDay = anchorDate != null ? anchorDate.getDayOfMonth() : base.getDayOfMonth();
            int day = Math.min(anchorDay, target.lengthOfMonth());
            return target.withDayOfMonth(day);
        }
        // 自定义周期：按天推进，至少 1 天
        int days = Math.max(1, cycleValue);
        return base.plusDays(days);
    }

    /**
     * 月均费用。自定义周期按实际周期天数折算。
     */
    public static double monthlyCost(String cycleType, int cycleValue, double price) {
        if (price <= 0) {
            return 0;
        }
        if (cycleType == null) {
            return price;
        }
        switch (cycleType) {
            case Subscription.CYCLE_MONTHLY:
                return price;
            case Subscription.CYCLE_QUARTERLY:
                return price / 3.0;
            case Subscription.CYCLE_HALF_YEARLY:
                return price / 6.0;
            case Subscription.CYCLE_YEARLY:
                return price / 12.0;
            case Subscription.CYCLE_CUSTOM:
                if (cycleValue <= 0) {
                    return price;
                }
                return price / cycleValue * DAYS_PER_MONTH;
            default:
                return price;
        }
    }

    public static double monthlyCost(Subscription s) {
        if (s == null) {
            return 0;
        }
        return monthlyCost(s.getCycleType(), s.getCycleValue(), s.getPrice());
    }

    /**
     * 年度预计费用 = 月均费用 * 12。
     */
    public static double yearlyCost(Subscription s) {
        return monthlyCost(s) * 12.0;
    }

    /**
     * 当前周期剩余天数。已到期返回 0 或负数。
     */
    public static long remainingDays(Subscription s) {
        LocalDate end = DateUtils.parseDate(s == null ? null : s.getEndDate());
        if (end == null) {
            return 0;
        }
        return ChronoUnit.DAYS.between(DateUtils.today(), end);
    }

    /**
     * 估算已归档订阅从开始到结束共经历多少个计费周期，用于历史累计支出统计。
     */
    public static int countCycles(Subscription s) {
        if (s == null) {
            return 0;
        }
        LocalDate start = DateUtils.parseDate(s.getStartDate());
        LocalDate end = DateUtils.parseDate(s.getEndDate());
        if (start == null || end == null || end.isBefore(start)) {
            return 0;
        }
        LocalDate cursor = start;
        int cycles = 0;
        final int guard = 2000;
        while (cycles < guard) {
            LocalDate next = advanceCycle(cursor, start, s.getCycleType(), s.getCycleValue());
            if (next == null || next.isAfter(end)) {
                break;
            }
            cycles++;
            cursor = next;
        }
        // 到期日期落在周期中间时，视为已进入并支付了该周期
        if (cursor.isBefore(end)) {
            cycles++;
        }
        return cycles;
    }

    /**
     * 历史累计支出（估算）：周期数 × 每周期价格。
     */
    public static double historicalSpend(Subscription s) {
        if (s == null) {
            return 0;
        }
        return countCycles(s) * s.getPrice();
    }

    public static String cycleLabel(String cycleType, int cycleValue) {
        if (cycleType == null) {
            return "月付";
        }
        switch (cycleType) {
            case Subscription.CYCLE_MONTHLY:
                return "月付";
            case Subscription.CYCLE_QUARTERLY:
                return "季付";
            case Subscription.CYCLE_HALF_YEARLY:
                return "半年付";
            case Subscription.CYCLE_YEARLY:
                return "年付";
            case Subscription.CYCLE_CUSTOM:
                return "自定义（" + cycleValue + "天）";
            default:
                return "月付";
        }
    }

    public static String statusLabel(String status) {
        if (Subscription.STATUS_ACTIVE.equals(status)) {
            return "有效";
        }
        if (Subscription.STATUS_PENDING_ARCHIVE.equals(status)) {
            return "待归档";
        }
        if (Subscription.STATUS_ARCHIVED.equals(status)) {
            return "已归档";
        }
        return status == null ? "" : status;
    }
}
