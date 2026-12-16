package com.example.subscriptionmanager.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.manager.BudgetManager;
import com.example.subscriptionmanager.manager.SpendingChangeAnalyzer;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.ui.widget.BarChartView;
import com.example.subscriptionmanager.ui.widget.PieChartView;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.example.subscriptionmanager.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 费用分析：月均总支出、年度预计支出、预算进度与预警、分类占比饼图、单项费用排行。
 */
public class AnalysisFragment extends Fragment implements Refreshable {

    private BudgetManager budgetManager;
    private CurrencyManager currencyManager;
    private SpendingChangeAnalyzer changeAnalyzer;

    private TextView tvMonthlyTotal;
    private TextView tvYearlyTotal;
    private TextView tvBudgetUse;
    private TextView tvBudgetWarning;
    private TextView tvRankingEmpty;
    private TextView tvHistoricalSpend;
    private TextView tvPendingMonthly;
    private ProgressBar progressBudget;
    private PieChartView pieChart;
    private LinearLayout llLegend;
    private BarChartView barChart;

    private TextView tvThisMonthLabel;
    private TextView tvLastMonthLabel;
    private TextView tvThisMonthSpend;
    private TextView tvLastMonthSpend;
    private TextView tvChangePercent;
    private TextView tvChangeSummary;
    private LinearLayout llChangeDetails;

    private int[] palette;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_analysis, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        budgetManager = new BudgetManager(requireContext());
        currencyManager = CurrencyManager.getInstance(requireContext());
        changeAnalyzer = new SpendingChangeAnalyzer(requireContext());
        palette = new int[]{
                ContextCompat.getColor(requireContext(), R.color.chart_1),
                ContextCompat.getColor(requireContext(), R.color.chart_2),
                ContextCompat.getColor(requireContext(), R.color.chart_3),
                ContextCompat.getColor(requireContext(), R.color.chart_4),
                ContextCompat.getColor(requireContext(), R.color.chart_5),
                ContextCompat.getColor(requireContext(), R.color.chart_6)
        };

        tvMonthlyTotal = view.findViewById(R.id.tvMonthlyTotal);
        tvYearlyTotal = view.findViewById(R.id.tvYearlyTotal);
        tvBudgetUse = view.findViewById(R.id.tvBudgetUse);
        tvBudgetWarning = view.findViewById(R.id.tvBudgetWarning);
        tvRankingEmpty = view.findViewById(R.id.tvRankingEmpty);
        tvHistoricalSpend = view.findViewById(R.id.tvHistoricalSpend);
        tvPendingMonthly = view.findViewById(R.id.tvPendingMonthly);
        progressBudget = view.findViewById(R.id.progressBudget);
        pieChart = view.findViewById(R.id.pieChart);
        llLegend = view.findViewById(R.id.llLegend);
        barChart = view.findViewById(R.id.barChart);
        tvThisMonthLabel = view.findViewById(R.id.tvThisMonthLabel);
        tvLastMonthLabel = view.findViewById(R.id.tvLastMonthLabel);
        tvThisMonthSpend = view.findViewById(R.id.tvThisMonthSpend);
        tvLastMonthSpend = view.findViewById(R.id.tvLastMonthSpend);
        tvChangePercent = view.findViewById(R.id.tvChangePercent);
        tvChangeSummary = view.findViewById(R.id.tvChangeSummary);
        llChangeDetails = view.findViewById(R.id.llChangeDetails);

        view.findViewById(R.id.btnSetBudget).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void refresh() {
        if (getView() == null) {
            return;
        }
        double monthly = budgetManager.getMonthlyTotal();
        tvMonthlyTotal.setText(currencyManager.money(monthly));
        tvYearlyTotal.setText("年度预计支出：" + currencyManager.money(budgetManager.getYearlyTotal()));
        bindBudget(monthly);
        bindSpendingChange();
        bindCategoryChart();
        bindRanking();
        tvHistoricalSpend.setText(currencyManager.money(budgetManager.getHistoricalSpend()));
        tvPendingMonthly.setText(currencyManager.money(budgetManager.getPendingArchiveMonthlyTotal()));
    }

    private void bindBudget(double monthly) {
        double budget = budgetManager.getMonthlyBudget();
        int primary = ContextCompat.getColor(requireContext(), R.color.primary);
        int danger = ContextCompat.getColor(requireContext(), R.color.danger);
        if (budget <= 0) {
            tvBudgetUse.setText("尚未设置月度预算");
            progressBudget.setProgress(0);
            progressBudget.setProgressTintList(ColorStateList.valueOf(primary));
            tvBudgetWarning.setVisibility(View.GONE);
            return;
        }
        int percent = (int) Math.round(monthly / budget * 100.0);
        tvBudgetUse.setText("预算 " + currencyManager.money(budget) + " · 已使用 " + percent + "%");
        progressBudget.setProgress(Math.max(0, Math.min(100, percent)));
        if (monthly > budget + 0.0001) {
            tvBudgetWarning.setVisibility(View.VISIBLE);
            tvBudgetWarning.setText("预算预警：月均支出已超出预算 " + currencyManager.money(monthly - budget)
                    + "，可考虑取消或降级部分订阅。");
            progressBudget.setProgressTintList(ColorStateList.valueOf(danger));
        } else {
            tvBudgetWarning.setVisibility(View.GONE);
            progressBudget.setProgressTintList(ColorStateList.valueOf(primary));
        }
    }

    /** 订阅支出变化：本月 vs 上月、新增/归档订阅与涨跌比例。 */
    private void bindSpendingChange() {
        SpendingChangeAnalyzer.SpendingChange change = changeAnalyzer.analyze();
        tvThisMonthLabel.setText(change.thisMonth.getMonthValue() + "月支出");
        tvLastMonthLabel.setText(change.lastMonth.getMonthValue() + "月支出");
        tvThisMonthSpend.setText(currencyManager.money(change.thisMonthSpend));
        tvLastMonthSpend.setText(currencyManager.money(change.lastMonthSpend));

        int danger = ContextCompat.getColor(requireContext(), R.color.danger_text);
        int success = ContextCompat.getColor(requireContext(), R.color.success_text);
        int archived = ContextCompat.getColor(requireContext(), R.color.archived_text);
        int secondary = ContextCompat.getColor(requireContext(), R.color.text_secondary);

        boolean flat = Math.abs(change.difference) < 0.005;
        if (flat) {
            tvChangePercent.setText("持平");
            tvChangePercent.setBackgroundResource(R.drawable.bg_badge_archived);
            tvChangePercent.setTextColor(archived);
        } else if (change.percentChange == null) {
            // 上月无支出，本月出现支出：无法计算百分比
            tvChangePercent.setText(change.difference > 0 ? "上月无支出" : "本月无支出");
            if (change.difference > 0) {
                tvChangePercent.setBackgroundResource(R.drawable.bg_badge_danger);
                tvChangePercent.setTextColor(danger);
            } else {
                tvChangePercent.setBackgroundResource(R.drawable.bg_badge_active);
                tvChangePercent.setTextColor(success);
            }
        } else {
            double percent = change.percentChange;
            if (change.difference > 0) {
                tvChangePercent.setText(String.format(Locale.CHINA, "↑ %.1f%%", Math.abs(percent)));
                tvChangePercent.setBackgroundResource(R.drawable.bg_badge_danger);
                tvChangePercent.setTextColor(danger);
            } else {
                tvChangePercent.setText(String.format(Locale.CHINA, "↓ %.1f%%", Math.abs(percent)));
                tvChangePercent.setBackgroundResource(R.drawable.bg_badge_active);
                tvChangePercent.setTextColor(success);
            }
        }

        StringBuilder summary = new StringBuilder();
        summary.append("较上月");
        if (flat) {
            summary.append("持平");
        } else {
            summary.append(change.difference > 0 ? "增加 " : "减少 ");
            summary.append(currencyManager.money(Math.abs(change.difference)));
            if (change.percentChange != null) {
                summary.append(String.format(Locale.CHINA, "（%+.1f%%）", change.percentChange));
            }
        }
        summary.append("；本月新增订阅 ").append(change.newSubscriptions.size())
                .append(" 笔，已归档 ").append(change.archivedSubscriptions.size()).append(" 笔。");
        tvChangeSummary.setText(summary.toString());

        // 明细：新增订阅 / 本月归档订阅 / 其他变动兜底
        llChangeDetails.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        boolean hasDetail = false;
        if (!change.newSubscriptions.isEmpty()) {
            hasDetail = true;
            llChangeDetails.addView(createChangeSectionHeader(
                    "本月新增订阅（" + change.newSubscriptions.size() + "）", density));
            for (SpendingChangeAnalyzer.ChangeItem item : change.newSubscriptions) {
                String amountText;
                int amountColor;
                if (item.countedInCurrent) {
                    amountText = "+" + currencyManager.money(item.monthlyCost);
                    amountColor = danger;
                } else {
                    amountText = "已归档";
                    amountColor = secondary;
                }
                llChangeDetails.addView(createChangeRow(
                        describeSubscription(item.subscription), amountText, amountColor, density));
            }
        }
        if (!change.archivedSubscriptions.isEmpty()) {
            hasDetail = true;
            llChangeDetails.addView(createChangeSectionHeader(
                    "本月已归档订阅（" + change.archivedSubscriptions.size() + "）", density));
            for (SpendingChangeAnalyzer.ChangeItem item : change.archivedSubscriptions) {
                String amountText;
                int amountColor;
                if (item.existedLastMonth) {
                    amountText = "-" + currencyManager.money(item.monthlyCost);
                    amountColor = success;
                } else {
                    amountText = "本月新增并归档";
                    amountColor = secondary;
                }
                llChangeDetails.addView(createChangeRow(
                        describeSubscription(item.subscription), amountText, amountColor, density));
            }
        }
        if (Math.abs(change.otherChange) >= 0.005) {
            hasDetail = true;
            String text = (change.otherChange > 0 ? "+" : "-")
                    + currencyManager.money(Math.abs(change.otherChange));
            llChangeDetails.addView(createChangeRow(
                    "其他变动（上月已归档、价格/周期调整等）", text,
                    change.otherChange > 0 ? danger : success, density));
        }
        if (!hasDetail) {
            TextView none = new TextView(requireContext());
            none.setText("本月订阅构成与价格均无变化。");
            none.setTextSize(13);
            none.setTextColor(secondary);
            none.setPadding(0, (int) (8 * density), 0, (int) (2 * density));
            llChangeDetails.addView(none);
        }
    }

    private String describeSubscription(Subscription s) {
        String plan = s.getPlan() == null ? "" : s.getPlan().trim();
        return s.getName() + (plan.isEmpty() ? "" : "（" + plan + "）");
    }

    private TextView createChangeSectionHeader(String text, float density) {
        TextView header = new TextView(requireContext());
        header.setText(text);
        header.setTextSize(12);
        header.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        header.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        header.setPadding(0, (int) (8 * density), 0, (int) (2 * density));
        return header;
    }

    private LinearLayout createChangeRow(String label, String amountText, int amountColor, float density) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, (int) (4 * density), 0, (int) (4 * density));

        TextView name = new TextView(requireContext());
        name.setText(label);
        name.setTextSize(13);
        name.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        name.setLayoutParams(nlp);
        row.addView(name);

        TextView amount = new TextView(requireContext());
        amount.setText(amountText);
        amount.setTextSize(13);
        amount.setTextColor(amountColor);
        amount.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.setMarginStart((int) (8 * density));
        amount.setLayoutParams(alp);
        row.addView(amount);
        return row;
    }

    private void bindCategoryChart() {
        List<BudgetManager.CategoryShare> shares = budgetManager.getCategoryShares();
        List<PieChartView.Slice> slices = new ArrayList<>();
        llLegend.removeAllViews();
        if (shares.isEmpty()) {
            pieChart.setData(slices);
            TextView empty = new TextView(requireContext());
            empty.setText("暂无有效订阅数据");
            empty.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            empty.setTextSize(13);
            llLegend.addView(empty);
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < shares.size(); i++) {
            BudgetManager.CategoryShare share = shares.get(i);
            int color = palette[i % palette.length];
            slices.add(new PieChartView.Slice(share.category, (float) share.monthlyCost, color));
            llLegend.addView(createLegendRow(share, color, density));
        }
        pieChart.setData(slices);
    }

    private View createLegendRow(BudgetManager.CategoryShare share, int color, float density) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, (int) (5 * density), 0, (int) (5 * density));

        View dot = new View(requireContext());
        int dotSize = (int) (10 * density);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dotSize, dotSize);
        dot.setLayoutParams(dlp);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(color);
        dot.setBackground(oval);
        row.addView(dot);

        TextView name = new TextView(requireContext());
        name.setText(share.category);
        name.setTextSize(13);
        name.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nlp.setMarginStart((int) (8 * density));
        name.setLayoutParams(nlp);
        row.addView(name);

        TextView value = new TextView(requireContext());
        value.setText(currencyManager.money(share.monthlyCost) + "（" + FormatUtils.percent(share.ratio) + "）");
        value.setTextSize(13);
        value.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        row.addView(value);
        return row;
    }

    private void bindRanking() {
        List<Subscription> ranking = budgetManager.getRankingByMonthlyCost();
        List<BarChartView.Bar> bars = new ArrayList<>();
        for (int i = 0; i < ranking.size(); i++) {
            Subscription s = ranking.get(i);
            float monthly = (float) currencyManager.monthlyCostOf(s);
            bars.add(new BarChartView.Bar(s.getName(), monthly, currencyManager.money(monthly),
                    palette[i % palette.length]));
        }
        barChart.setData(bars);
        if (bars.isEmpty()) {
            barChart.setVisibility(View.GONE);
            tvRankingEmpty.setVisibility(View.VISIBLE);
        } else {
            barChart.setVisibility(View.VISIBLE);
            tvRankingEmpty.setVisibility(View.GONE);
        }
    }
}
