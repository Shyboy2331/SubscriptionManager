package com.example.subscriptionmanager.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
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
import com.example.subscriptionmanager.manager.AnomalyDetector;
import com.example.subscriptionmanager.manager.BudgetManager;
import com.example.subscriptionmanager.manager.SubscriptionManager;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.DateUtils;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.example.subscriptionmanager.util.SubscriptionCalculator;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 首页：有效/待归档数量、本月预计支出、预算使用情况、近期到期订阅、添加入口。
 */
public class HomeFragment extends Fragment implements Refreshable {

    private BudgetManager budgetManager;
    private SubscriptionManager subscriptionManager;
    private CurrencyManager currencyManager;
    private AnomalyDetector anomalyDetector;

    private TextView tvActiveCount;
    private TextView tvPendingCount;
    private TextView tvMonthly;
    private TextView tvYearly;
    private TextView tvBudgetStatus;
    private TextView tvBudgetWarning;
    private ProgressBar progressBudget;
    private LinearLayout llUpcoming;
    private TextView tvNoUpcoming;
    private LinearLayout llAnomalies;
    private TextView tvAnomalyCount;
    private TextView tvAnomalyEmpty;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        budgetManager = new BudgetManager(requireContext());
        subscriptionManager = SubscriptionManager.getInstance(requireContext());
        currencyManager = CurrencyManager.getInstance(requireContext());
        anomalyDetector = new AnomalyDetector(requireContext());

        tvActiveCount = view.findViewById(R.id.tvActiveCount);
        tvPendingCount = view.findViewById(R.id.tvPendingCount);
        tvMonthly = view.findViewById(R.id.tvMonthly);
        tvYearly = view.findViewById(R.id.tvYearly);
        tvBudgetStatus = view.findViewById(R.id.tvBudgetStatus);
        tvBudgetWarning = view.findViewById(R.id.tvBudgetWarning);
        progressBudget = view.findViewById(R.id.progressBudget);
        llUpcoming = view.findViewById(R.id.llUpcoming);
        tvNoUpcoming = view.findViewById(R.id.tvNoUpcoming);
        llAnomalies = view.findViewById(R.id.llAnomalies);
        tvAnomalyCount = view.findViewById(R.id.tvAnomalyCount);
        tvAnomalyEmpty = view.findViewById(R.id.tvAnomalyEmpty);

        view.findViewById(R.id.tvSetBudget).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));
        view.findViewById(R.id.btnAddSubscription).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AddEditSubscriptionActivity.class)));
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
        int active = subscriptionManager.getDao().countByStatus(Subscription.STATUS_ACTIVE);
        int pending = subscriptionManager.getDao().countByStatus(Subscription.STATUS_PENDING_ARCHIVE);
        tvActiveCount.setText(String.valueOf(active));
        tvPendingCount.setText(String.valueOf(pending));
        tvMonthly.setText(currencyManager.money(budgetManager.getMonthlyTotal()));
        tvYearly.setText(currencyManager.money(budgetManager.getYearlyTotal()));
        bindBudget();
        bindAnomalies();
        bindUpcoming();
    }

    private void bindBudget() {
        double budget = budgetManager.getMonthlyBudget();
        double total = budgetManager.getMonthlyTotal();
        int primary = ContextCompat.getColor(requireContext(), R.color.primary);
        int danger = ContextCompat.getColor(requireContext(), R.color.danger);

        if (budget <= 0) {
            tvBudgetStatus.setText("尚未设置月度预算，点击右上角“设置预算”");
            progressBudget.setProgress(0);
            progressBudget.setProgressTintList(ColorStateList.valueOf(primary));
            tvBudgetWarning.setVisibility(View.GONE);
            return;
        }
        int percent = (int) Math.round(total / budget * 100.0);
        tvBudgetStatus.setText("已使用 " + currencyManager.money(total) + " / " + currencyManager.money(budget)
                + "（" + percent + "%）");
        progressBudget.setProgress(Math.max(0, Math.min(100, percent)));
        if (total > budget + 0.0001) {
            tvBudgetWarning.setVisibility(View.VISIBLE);
            tvBudgetWarning.setText("预算预警：本月预计支出已超出预算 "
                    + currencyManager.money(total - budget) + "，建议检查是否需要取消部分订阅。");
            progressBudget.setProgressTintList(ColorStateList.valueOf(danger));
        } else {
            tvBudgetWarning.setVisibility(View.GONE);
            progressBudget.setProgressTintList(ColorStateList.valueOf(primary));
        }
    }

    /** 订阅异常提醒：集中到期、新增订阅撑爆预算、同一软件多条有效订阅。 */
    private void bindAnomalies() {
        List<AnomalyDetector.Anomaly> anomalies = anomalyDetector.detect();
        llAnomalies.removeAllViews();
        if (anomalies.isEmpty()) {
            tvAnomalyCount.setText("正常");
            tvAnomalyCount.setBackgroundResource(R.drawable.bg_badge_active);
            tvAnomalyCount.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_text));
            tvAnomalyEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvAnomalyEmpty.setVisibility(View.GONE);
        tvAnomalyCount.setText("发现 " + anomalies.size() + " 项");
        tvAnomalyCount.setBackgroundResource(R.drawable.bg_badge_danger);
        tvAnomalyCount.setTextColor(ContextCompat.getColor(requireContext(), R.color.danger_text));

        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < anomalies.size(); i++) {
            AnomalyDetector.Anomaly anomaly = anomalies.get(i);
            LinearLayout item = new LinearLayout(requireContext());
            item.setOrientation(LinearLayout.VERTICAL);
            item.setBackgroundResource(R.drawable.bg_badge_danger);
            item.setPadding((int) (10 * density), (int) (8 * density),
                    (int) (10 * density), (int) (8 * density));
            LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                itemLp.topMargin = (int) (8 * density);
            }
            item.setLayoutParams(itemLp);

            TextView title = new TextView(requireContext());
            title.setText(anomaly.title);
            title.setTextSize(13);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setTextColor(ContextCompat.getColor(requireContext(), R.color.danger_text));
            item.addView(title);

            TextView message = new TextView(requireContext());
            message.setText(anomaly.message);
            message.setTextSize(12);
            message.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
            message.setLineSpacing(0, 1.15f);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mlp.topMargin = (int) (3 * density);
            message.setLayoutParams(mlp);
            item.addView(message);

            llAnomalies.addView(item);
        }
    }

    private void bindUpcoming() {
        llUpcoming.removeAllViews();
        LocalDate today = DateUtils.today();
        List<Subscription> upcoming = new ArrayList<>();
        for (Subscription s : budgetManager.getCurrentSubscriptions()) {
            LocalDate end = DateUtils.parseDate(s.getEndDate());
            if (end == null) {
                continue;
            }
            long days = ChronoUnit.DAYS.between(today, end);
            // 近期到期：今天起 7 天内（含已逾期的异常情况由启动检查处理）
            if (days >= 0 && days <= 7) {
                upcoming.add(s);
            }
        }
        // getCurrent() 已按 end_date 升序排列
        if (upcoming.isEmpty()) {
            tvNoUpcoming.setVisibility(View.VISIBLE);
            return;
        }
        tvNoUpcoming.setVisibility(View.GONE);
        int shown = Math.min(upcoming.size(), 5);
        for (int i = 0; i < shown; i++) {
            final Subscription s = upcoming.get(i);
            llUpcoming.addView(createUpcomingRow(s, today));
        }
    }

    private View createUpcomingRow(final Subscription s, LocalDate today) {
        float density = getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, (int) (10 * density), 0, (int) (10 * density));
        row.setBackgroundResource(android.R.drawable.list_selector_background);
        row.setClickable(true);

        LinearLayout texts = new LinearLayout(requireContext());
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        texts.setLayoutParams(tlp);

        TextView name = new TextView(requireContext());
        name.setText(s.getName());
        name.setTextSize(14);
        name.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
        name.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(name);

        LocalDate end = DateUtils.parseDate(s.getEndDate());
        long days = end == null ? 0 : ChronoUnit.DAYS.between(today, end);
        TextView date = new TextView(requireContext());
        String dayText = days == 0 ? "今天到期" : ("剩余 " + days + " 天");
        date.setText("到期日 " + s.getEndDate() + " · " + dayText + " · " + currencyManager.moneyNative(s.getPrice(), s.getCurrency()));
        date.setTextSize(12);
        date.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
        date.setPadding(0, (int) (2 * density), 0, 0);
        texts.addView(date);

        row.addView(texts);

        TextView badge = new TextView(requireContext());
        if (s.isPendingArchive()) {
            badge.setText("待归档");
            badge.setBackgroundResource(R.drawable.bg_badge_pending);
            badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.warning_text));
        } else {
            badge.setText("有效");
            badge.setBackgroundResource(R.drawable.bg_badge_active);
            badge.setTextColor(ContextCompat.getColor(requireContext(), R.color.success_text));
        }
        badge.setTextSize(11);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding((int) (8 * density), (int) (3 * density), (int) (8 * density), (int) (3 * density));
        row.addView(badge);

        row.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), SubscriptionDetailActivity.class);
            intent.putExtra(SubscriptionDetailActivity.EXTRA_SUB_ID, s.getId());
            startActivity(intent);
        });
        return row;
    }
}
