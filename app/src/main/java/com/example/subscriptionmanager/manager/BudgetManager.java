package com.example.subscriptionmanager.manager;

import android.content.Context;

import com.example.subscriptionmanager.data.SubscriptionDao;
import com.example.subscriptionmanager.data.SettingsDao;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.CurrencyManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 费用分析与预算管理。只统计当前订阅（有效 + 待归档），已归档记录不参与预算与预测。
 *
 * 所有金额对外均以“当前显示货币”表示：每条订阅的官方定价先按实时汇率换算后再汇总。
 * 预算在数据库中以人民币（基准货币）保存，切换显示货币时按汇率换算展示，保证实际预算不变。
 */
public class BudgetManager {

    private final SubscriptionDao subscriptionDao;
    private final SettingsDao settingsDao;
    private final CurrencyManager currencyManager;

    public BudgetManager(Context context) {
        this.subscriptionDao = new SubscriptionDao(context);
        this.settingsDao = new SettingsDao(context);
        this.currencyManager = CurrencyManager.getInstance(context);
    }

    /** 月度预算（当前显示货币）。 */
    public double getMonthlyBudget() {
        double baseBudget = settingsDao.getMonthlyBudget();
        return currencyManager.convert(baseBudget, CurrencyManager.BASE_CURRENCY,
                currencyManager.getDisplayCurrency());
    }

    /** 设置月度预算（传入当前显示货币金额，内部换算为基准货币 CNY 保存）。 */
    public void setMonthlyBudget(double displayBudget) {
        double baseBudget = currencyManager.convert(displayBudget, currencyManager.getDisplayCurrency(),
                CurrencyManager.BASE_CURRENCY);
        settingsDao.setMonthlyBudget(baseBudget);
    }

    public List<Subscription> getCurrentSubscriptions() {
        return subscriptionDao.getCurrent();
    }

    public List<Subscription> getArchivedSubscriptions() {
        return subscriptionDao.getArchived(null, null);
    }

    /** 当前有效订阅的月均总支出（显示货币）。 */
    public double getMonthlyTotal() {
        double total = 0;
        for (Subscription s : getCurrentSubscriptions()) {
            total += currencyManager.monthlyCostOf(s);
        }
        return total;
    }

    /** 年度预计支出 = 月均总支出 * 12（显示货币）。 */
    public double getYearlyTotal() {
        return getMonthlyTotal() * 12.0;
    }

    public boolean isBudgetSet() {
        return getMonthlyBudget() > 0;
    }

    public boolean isOverBudget() {
        double budget = getMonthlyBudget();
        return budget > 0 && getMonthlyTotal() > budget + 0.0001;
    }

    public double getRemainingBudget() {
        double budget = getMonthlyBudget();
        return budget > 0 ? budget - getMonthlyTotal() : 0;
    }

    /** 预算使用比例，范围 0~1（无预算时返回 0）。 */
    public double getBudgetUsageRatio() {
        double budget = getMonthlyBudget();
        if (budget <= 0) {
            return 0;
        }
        return getMonthlyTotal() / budget;
    }

    /** 当前订阅按分类汇总的月均费用（显示货币）。 */
    public Map<String, Double> getCategoryMonthlyTotals() {
        Map<String, Double> map = new LinkedHashMap<>();
        for (Subscription s : getCurrentSubscriptions()) {
            String category = s.getCategory() == null || s.getCategory().isEmpty()
                    ? "其他" : s.getCategory();
            Double old = map.get(category);
            map.put(category, (old == null ? 0 : old) + currencyManager.monthlyCostOf(s));
        }
        return map;
    }

    /** 分类占比列表，按金额从高到低排序。 */
    public List<CategoryShare> getCategoryShares() {
        Map<String, Double> totals = getCategoryMonthlyTotals();
        double sum = 0;
        for (double v : totals.values()) {
            sum += v;
        }
        List<CategoryShare> shares = new ArrayList<>();
        for (Map.Entry<String, Double> e : totals.entrySet()) {
            if (e.getValue() <= 0) {
                continue;
            }
            double ratio = sum > 0 ? e.getValue() / sum : 0;
            shares.add(new CategoryShare(e.getKey(), e.getValue(), ratio));
        }
        Collections.sort(shares, new Comparator<CategoryShare>() {
            @Override
            public int compare(CategoryShare a, CategoryShare b) {
                return Double.compare(b.monthlyCost, a.monthlyCost);
            }
        });
        return shares;
    }

    /** 当前订阅按单项月均费用（显示货币）从高到低排序。 */
    public List<Subscription> getRankingByMonthlyCost() {
        List<Subscription> list = new ArrayList<>(getCurrentSubscriptions());
        Collections.sort(list, new Comparator<Subscription>() {
            @Override
            public int compare(Subscription a, Subscription b) {
                return Double.compare(currencyManager.monthlyCostOf(b),
                        currencyManager.monthlyCostOf(a));
            }
        });
        return list;
    }

    /** 历史累计订阅支出（已归档订阅按经历周期估算，换算为显示货币）。 */
    public double getHistoricalSpend() {
        double total = 0;
        for (Subscription s : getArchivedSubscriptions()) {
            total += currencyManager.historicalSpendOf(s);
        }
        return total;
    }

    /** 待归档订阅的月均费用（显示货币），用于提示“若不续费每月可节省”。 */
    public double getPendingArchiveMonthlyTotal() {
        double total = 0;
        for (Subscription s : getCurrentSubscriptions()) {
            if (s.isPendingArchive()) {
                total += currencyManager.monthlyCostOf(s);
            }
        }
        return total;
    }

    public static class CategoryShare {
        public final String category;
        public final double monthlyCost;
        public final double ratio;

        public CategoryShare(String category, double monthlyCost, double ratio) {
            this.category = category;
            this.monthlyCost = monthlyCost;
            this.ratio = ratio;
        }
    }
}
