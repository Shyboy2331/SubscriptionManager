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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 订阅异常检测（在普通到期提醒之外的主动风险识别）：
 * 1. 多笔有效订阅集中在短时间内到期（默认 7 天窗口内达到 3 笔）；
 * 2. 本月新增订阅导致或加重月度预算超额；
 * 3. 同一软件存在多条有效订阅（名称归一化后相同，提示用户检查是否重复订阅/多档位并行）。
 */
public class AnomalyDetector {

    /** 集中到期窗口天数（含首尾）。 */
    public static final int CONCENTRATED_WINDOW_DAYS = 7;
    /** 窗口内达到多少笔有效订阅算“集中到期”。 */
    public static final int CONCENTRATED_MIN_COUNT = 3;

    public enum Type {
        NEW_SUB_BUDGET_OVER,
        CONCENTRATED_EXPIRY,
        DUPLICATE_ACTIVE
    }

    public static class Anomaly {
        public final Type type;
        public final String title;
        public final String message;

        public Anomaly(Type type, String title, String message) {
            this.type = type;
            this.title = title;
            this.message = message;
        }
    }

    private final SubscriptionDao subscriptionDao;
    private final BudgetManager budgetManager;
    private final CurrencyManager currencyManager;

    public AnomalyDetector(Context context) {
        this.subscriptionDao = new SubscriptionDao(context);
        this.budgetManager = new BudgetManager(context);
        this.currencyManager = CurrencyManager.getInstance(context);
    }

    public List<Anomaly> detect() {
        List<Anomaly> anomalies = new ArrayList<>();
        List<Subscription> current = subscriptionDao.getCurrent();
        List<Subscription> active = new ArrayList<>();
        for (Subscription s : current) {
            if (Subscription.STATUS_ACTIVE.equals(s.getStatus())) {
                active.add(s);
            }
        }

        detectBudgetOverrunByNewSubscriptions(anomalies, current);
        detectConcentratedExpiry(anomalies, active);
        detectDuplicateActive(anomalies, active);
        return anomalies;
    }

    // ------------------------------------------------------------------
    // 3. 同一软件多条有效订阅
    // ------------------------------------------------------------------

    private void detectDuplicateActive(List<Anomaly> anomalies, List<Subscription> active) {
        Map<String, List<Subscription>> groups = new LinkedHashMap<>();
        for (Subscription s : active) {
            String key = normalizeName(s.getName());
            if (key.isEmpty()) {
                continue;
            }
            List<Subscription> list = groups.get(key);
            if (list == null) {
                list = new ArrayList<>();
                groups.put(key, list);
            }
            list.add(s);
        }
        for (Map.Entry<String, List<Subscription>> entry : groups.entrySet()) {
            List<Subscription> list = entry.getValue();
            if (list.size() < 2) {
                continue;
            }
            String displayName = list.get(0).getName() == null ? "" : list.get(0).getName().trim();
            StringBuilder plans = new StringBuilder();
            double total = 0.0;
            for (Subscription s : list) {
                String plan = s.getPlan() == null ? "" : s.getPlan().trim();
                if (plans.length() > 0) {
                    plans.append("、");
                }
                plans.append(plan.isEmpty() ? "未填写档位" : plan);
                total += currencyManager.monthlyCostOf(s);
            }
            String message = "“" + displayName + "”存在 " + list.size() + " 条有效订阅（" + plans
                    + "），月均合计 " + currencyManager.money(total) + "，请确认是否重复订阅或同时开通了多个档位。";
            anomalies.add(new Anomaly(Type.DUPLICATE_ACTIVE, "同一软件存在多条有效订阅", message));
        }
    }

    /** 归一化名称：去首尾空白、全角空格，统一小写，便于识别大小写/空格差异。 */
    private String normalizeName(String name) {
        if (name == null) {
            return "";
        }
        return name.trim().replace('\u3000', ' ').replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------
    // 2. 新增订阅导致预算超额
    // ------------------------------------------------------------------

    private void detectBudgetOverrunByNewSubscriptions(List<Anomaly> anomalies, List<Subscription> current) {
        double budget = budgetManager.getMonthlyBudget();
        if (budget <= 0.0001) {
            return;
        }
        double total = 0.0;
        for (Subscription s : current) {
            total += currencyManager.monthlyCostOf(s);
        }
        if (total <= budget + 0.0001) {
            return;
        }

        YearMonth thisMonth = YearMonth.from(DateUtils.today());
        int newCount = 0;
        double newTotal = 0.0;
        for (Subscription s : current) {
            LocalDate start = DateUtils.parseDate(s.getStartDate());
            if (start != null && YearMonth.from(start).equals(thisMonth)) {
                double cost = currencyManager.monthlyCostOf(s);
                if (cost > 0) {
                    newCount++;
                    newTotal += cost;
                }
            }
        }
        if (newCount == 0 || newTotal <= 0.0001) {
            return;
        }

        double over = total - budget;
        double before = total - newTotal;
        String message;
        if (before <= budget + 0.0001) {
            message = "本月新增 " + newCount + " 笔订阅（月均 +" + currencyManager.money(newTotal)
                    + "），使月均支出达到 " + currencyManager.money(total)
                    + "，超出月度预算 " + currencyManager.money(budget)
                    + " 共 " + currencyManager.money(over) + "。建议检查新订阅是否必要。";
        } else {
            message = "月度预算已超额 " + currencyManager.money(over)
                    + "，本月新增 " + newCount + " 笔订阅（月均 +" + currencyManager.money(newTotal)
                    + "）进一步推高了支出，当前月均 " + currencyManager.money(total)
                    + "（预算 " + currencyManager.money(budget) + "）。";
        }
        anomalies.add(new Anomaly(Type.NEW_SUB_BUDGET_OVER, "新增订阅导致预算超额", message));
    }

    // ------------------------------------------------------------------
    // 1. 多笔订阅集中到期
    // ------------------------------------------------------------------

    private void detectConcentratedExpiry(List<Anomaly> anomalies, List<Subscription> active) {
        List<Subscription> dated = new ArrayList<>();
        for (Subscription s : active) {
            if (DateUtils.parseDate(s.getEndDate()) != null) {
                dated.add(s);
            }
        }
        if (dated.size() < CONCENTRATED_MIN_COUNT) {
            return;
        }
        Collections.sort(dated, new Comparator<Subscription>() {
            @Override
            public int compare(Subscription a, Subscription b) {
                int cmp = DateUtils.parseDate(a.getEndDate()).compareTo(DateUtils.parseDate(b.getEndDate()));
                if (cmp != 0) {
                    return cmp;
                }
                return Long.compare(a.getId(), b.getId());
            }
        });

        int i = 0;
        while (i < dated.size()) {
            LocalDate windowStart = DateUtils.parseDate(dated.get(i).getEndDate());
            LocalDate windowLimit = windowStart.plusDays(CONCENTRATED_WINDOW_DAYS - 1L);
            int j = i;
            while (j + 1 < dated.size()
                    && !DateUtils.parseDate(dated.get(j + 1).getEndDate()).isAfter(windowLimit)) {
                j++;
            }
            int count = j - i + 1;
            if (count >= CONCENTRATED_MIN_COUNT) {
                LocalDate windowEnd = DateUtils.parseDate(dated.get(j).getEndDate());
                StringBuilder names = new StringBuilder();
                double total = 0.0;
                for (int k = i; k <= j; k++) {
                    Subscription s = dated.get(k);
                    if (names.length() > 0) {
                        names.append("、");
                    }
                    names.append(s.getName());
                    String plan = s.getPlan() == null ? "" : s.getPlan().trim();
                    if (!plan.isEmpty()) {
                        names.append("（").append(plan).append("）");
                    }
                    total += currencyManager.convertToDisplay(s.getPrice(), s.getCurrency());
                }
                String range = windowStart.equals(windowEnd)
                        ? windowStart.toString() + " 当天"
                        : windowStart.toString() + " 至 " + windowEnd.toString();
                String message = range + " 有 " + count + " 笔有效订阅集中到期：" + names
                        + "，预计扣费合计 " + currencyManager.money(total)
                        + "。建议错开扣费日或提前准备资金。";
                anomalies.add(new Anomaly(Type.CONCENTRATED_EXPIRY, "多笔订阅集中到期", message));
                i = j + 1;
            } else {
                i++;
            }
        }
    }
}
