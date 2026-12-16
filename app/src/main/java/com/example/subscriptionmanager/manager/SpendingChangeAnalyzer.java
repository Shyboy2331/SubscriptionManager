package com.example.subscriptionmanager.manager;

import android.content.Context;

import com.example.subscriptionmanager.data.SubscriptionDao;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.example.subscriptionmanager.util.DateUtils;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 订阅支出变化分析：对比“本月”和“上月”的订阅月均支出，并拆解变化原因。
 *
 * 统计口径（金额均为当前显示货币，与首页/分析页的月均支出一致）：
 * 1. 本月支出 = 当前所有有效/待归档订阅的月均费用合计（即当前月均总支出）；
 * 2. 上月支出 = 上月内曾经生效过的订阅的月均费用合计：
 *    开始日期早于本月 1 日，且（未归档 或 归档日期不早于上月 1 日）；
 * 3. 本月新增订阅 = 开始日期落在本月的订阅（含同月新增后归档的极端情况）；
 * 4. 本月已归档订阅 = 归档时间（archived_at，缺省用 archive_date / 到期日）落在本月的订阅。
 *
 * 差额拆解：本月支出 - 上月支出 = 本月新增且当前生效的订阅 + 本月归档且上月存在的订阅(负向) + 其他变动
 * 其他变动用于兜底（例如上月已归档、本月不再计入的记录，或价格/周期被编辑）。
 */
public class SpendingChangeAnalyzer {

    /** 单条变动明细。 */
    public static class ChangeItem {
        public final Subscription subscription;
        /** 该订阅的月均费用（当前显示货币）。 */
        public final double monthlyCost;
        /** 当前是否仍计入本月支出（有效/待归档）。 */
        public final boolean countedInCurrent;
        /** 上月是否曾经生效（用于判断本月归档是否真正减少支出）。 */
        public final boolean existedLastMonth;

        public ChangeItem(Subscription subscription, double monthlyCost,
                          boolean countedInCurrent, boolean existedLastMonth) {
            this.subscription = subscription;
            this.monthlyCost = monthlyCost;
            this.countedInCurrent = countedInCurrent;
            this.existedLastMonth = existedLastMonth;
        }
    }

    /** 支出变化分析结果。 */
    public static class SpendingChange {
        public final YearMonth thisMonth;
        public final YearMonth lastMonth;
        public final double thisMonthSpend;
        public final double lastMonthSpend;
        /** 本月 - 上月（正数表示支出增加）。 */
        public final double difference;
        /** 相对上月的涨跌幅百分比；上月支出为 0 时为 null。 */
        public final Double percentChange;
        public final List<ChangeItem> newSubscriptions;
        public final List<ChangeItem> archivedSubscriptions;
        /** 本月新增且当前生效的订阅带来的月均增加额。 */
        public final double newCurrentMonthlyTotal;
        /** 本月归档且上月存在的订阅减少的月均支出（正数表示减少额）。 */
        public final double archivedRemovedMonthlyTotal;
        /** 兜底的其他变动（上月已归档、价格/周期调整等），正数表示增加。 */
        public final double otherChange;

        SpendingChange(YearMonth thisMonth, YearMonth lastMonth,
                       double thisMonthSpend, double lastMonthSpend,
                       double difference, Double percentChange,
                       List<ChangeItem> newSubscriptions, List<ChangeItem> archivedSubscriptions,
                       double newCurrentMonthlyTotal, double archivedRemovedMonthlyTotal,
                       double otherChange) {
            this.thisMonth = thisMonth;
            this.lastMonth = lastMonth;
            this.thisMonthSpend = thisMonthSpend;
            this.lastMonthSpend = lastMonthSpend;
            this.difference = difference;
            this.percentChange = percentChange;
            this.newSubscriptions = newSubscriptions;
            this.archivedSubscriptions = archivedSubscriptions;
            this.newCurrentMonthlyTotal = newCurrentMonthlyTotal;
            this.archivedRemovedMonthlyTotal = archivedRemovedMonthlyTotal;
            this.otherChange = otherChange;
        }
    }

    private final SubscriptionDao dao;
    private final CurrencyManager currencyManager;

    public SpendingChangeAnalyzer(Context context) {
        this.dao = new SubscriptionDao(context);
        this.currencyManager = CurrencyManager.getInstance(context);
    }

    public SpendingChange analyze() {
        YearMonth thisMonth = YearMonth.from(DateUtils.today());
        YearMonth lastMonth = thisMonth.minusMonths(1);
        LocalDate thisMonthStart = thisMonth.atDay(1);
        LocalDate lastMonthStart = lastMonth.atDay(1);

        double thisSpend = 0.0;
        double lastSpend = 0.0;
        double newCurrentTotal = 0.0;
        double archivedRemovedTotal = 0.0;
        List<ChangeItem> newSubs = new ArrayList<>();
        List<ChangeItem> archivedSubs = new ArrayList<>();

        for (Subscription s : dao.getAll()) {
            LocalDate start = DateUtils.parseDate(s.getStartDate());
            if (start == null) {
                continue;
            }
            LocalDate archiveDate = resolveArchiveDate(s);
            boolean current = !s.isArchived();
            double cost = currencyManager.monthlyCostOf(s);

            // 本月支出采用当前月均总支出口径
            if (current) {
                thisSpend += cost;
            }

            // 上月是否曾经生效：上月之前（含上月）已开始，且上月内没有被归档
            boolean existedLastMonth = start.isBefore(thisMonthStart)
                    && (archiveDate == null || !archiveDate.isBefore(lastMonthStart));
            if (existedLastMonth) {
                lastSpend += cost;
            }

            if (YearMonth.from(start).equals(thisMonth)) {
                newSubs.add(new ChangeItem(s, cost, current, existedLastMonth));
                if (current) {
                    newCurrentTotal += cost;
                }
            }

            if (s.isArchived() && archiveDate != null && YearMonth.from(archiveDate).equals(thisMonth)) {
                archivedSubs.add(new ChangeItem(s, cost, false, existedLastMonth));
                if (existedLastMonth) {
                    archivedRemovedTotal += cost;
                }
            }
        }

        sortByCostDesc(newSubs);
        sortByCostDesc(archivedSubs);

        double difference = thisSpend - lastSpend;
        Double percent = lastSpend > 0.0001 ? (difference / lastSpend * 100.0) : null;
        double other = difference - newCurrentTotal + archivedRemovedTotal;
        if (Math.abs(other) < 0.005) {
            other = 0.0;
        }

        return new SpendingChange(thisMonth, lastMonth, thisSpend, lastSpend,
                difference, percent, newSubs, archivedSubs,
                newCurrentTotal, archivedRemovedTotal, other);
    }

    /** 归档时间：优先 archived_at 的日期部分，其次 archive_date，最后退回 end_date。 */
    private LocalDate resolveArchiveDate(Subscription s) {
        LocalDate fromArchivedAt = parseDatePrefix(s.getArchivedAt());
        if (fromArchivedAt != null) {
            return fromArchivedAt;
        }
        LocalDate archiveDate = DateUtils.parseDate(s.getArchiveDate());
        if (archiveDate != null) {
            return archiveDate;
        }
        if (s.isArchived()) {
            return DateUtils.parseDate(s.getEndDate());
        }
        return null;
    }

    private LocalDate parseDatePrefix(String dateTime) {
        if (dateTime == null) {
            return null;
        }
        String text = dateTime.trim();
        if (text.length() < 10) {
            return null;
        }
        return DateUtils.parseDate(text.substring(0, 10));
    }

    private void sortByCostDesc(List<ChangeItem> items) {
        Collections.sort(items, new Comparator<ChangeItem>() {
            @Override
            public int compare(ChangeItem a, ChangeItem b) {
                return Double.compare(b.monthlyCost, a.monthlyCost);
            }
        });
    }
}
