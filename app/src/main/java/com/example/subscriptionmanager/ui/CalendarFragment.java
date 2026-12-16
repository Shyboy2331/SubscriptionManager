package com.example.subscriptionmanager.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.data.SubscriptionDao;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.example.subscriptionmanager.util.DateUtils;
import com.example.subscriptionmanager.util.SubscriptionCalculator;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 订阅日历：
 * - 月历中标记每笔当前订阅（有效 + 待归档）的到期日；
 * - 蓝色圆点表示有效订阅，橙色圆点表示待归档订阅；
 * - 点击任意日期查看当天预计扣费项目与合计，点击明细行进入订阅详情。
 */
public class CalendarFragment extends Fragment implements Refreshable {

    private static final String[] WEEK_LABELS = {"日", "一", "二", "三", "四", "五", "六"};

    private SubscriptionDao subscriptionDao;
    private CurrencyManager currencyManager;

    private TextView tvMonthTitle;
    private LinearLayout llWeekHeader;
    private LinearLayout llCalendarGrid;
    private LinearLayout llSelectedList;
    private TextView tvSelectedDate;
    private TextView tvSelectedSummary;

    private YearMonth displayedMonth;
    private LocalDate selectedDate;
    private final Map<LocalDate, List<Subscription>> eventsByDate = new HashMap<>();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_calendar, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        subscriptionDao = new SubscriptionDao(requireContext());
        currencyManager = CurrencyManager.getInstance(requireContext());

        tvMonthTitle = view.findViewById(R.id.tvMonthTitle);
        llWeekHeader = view.findViewById(R.id.llWeekHeader);
        llCalendarGrid = view.findViewById(R.id.llCalendarGrid);
        llSelectedList = view.findViewById(R.id.llSelectedList);
        tvSelectedDate = view.findViewById(R.id.tvSelectedDate);
        tvSelectedSummary = view.findViewById(R.id.tvSelectedSummary);

        displayedMonth = YearMonth.from(DateUtils.today());
        selectedDate = DateUtils.today();

        buildWeekHeader();

        view.findViewById(R.id.btnPrevMonth).setOnClickListener(v -> changeMonth(-1));
        view.findViewById(R.id.btnNextMonth).setOnClickListener(v -> changeMonth(1));
        view.findViewById(R.id.btnToday).setOnClickListener(v -> {
            displayedMonth = YearMonth.from(DateUtils.today());
            selectedDate = DateUtils.today();
            rebuild();
        });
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
        if (displayedMonth == null) {
            displayedMonth = YearMonth.from(DateUtils.today());
        }
        if (selectedDate == null) {
            selectedDate = DateUtils.today();
        }
        loadEvents();
        rebuild();
    }

    /** 将当前订阅（有效 + 待归档）按到期日期分组，已归档订阅不进入日历。 */
    private void loadEvents() {
        eventsByDate.clear();
        List<Subscription> current = subscriptionDao.getCurrent();
        for (Subscription s : current) {
            LocalDate end = DateUtils.parseDate(s.getEndDate());
            if (end == null) {
                continue;
            }
            List<Subscription> list = eventsByDate.get(end);
            if (list == null) {
                list = new ArrayList<>();
                eventsByDate.put(end, list);
            }
            list.add(s);
        }
    }

    private void buildWeekHeader() {
        llWeekHeader.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        for (String label : WEEK_LABELS) {
            TextView tv = new TextView(requireContext());
            tv.setText(label);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary));
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tv.setLayoutParams(lp);
            tv.setPadding(0, (int) (4 * density), 0, (int) (4 * density));
            llWeekHeader.addView(tv);
        }
    }

    private void changeMonth(int delta) {
        displayedMonth = displayedMonth.plusMonths(delta);
        YearMonth todayMonth = YearMonth.from(DateUtils.today());
        if (displayedMonth.equals(todayMonth)) {
            selectedDate = DateUtils.today();
        } else {
            selectedDate = displayedMonth.atDay(1);
        }
        rebuild();
    }

    private void rebuild() {
        if (getView() == null) {
            return;
        }
        tvMonthTitle.setText(String.format(Locale.CHINA, "%d年%d月",
                displayedMonth.getYear(), displayedMonth.getMonthValue()));
        rebuildGrid();
        bindDayDetail();
    }

    private void rebuildGrid() {
        llCalendarGrid.removeAllViews();
        LocalDate firstDay = displayedMonth.atDay(1);
        // DayOfWeek: MONDAY=1 ... SUNDAY=7；周首为周日，因此偏移 = value % 7
        int offset = firstDay.getDayOfWeek().getValue() % 7;
        LocalDate gridStart = firstDay.minusDays(offset);
        float density = getResources().getDisplayMetrics().density;
        int rowHeight = (int) (46 * density);

        for (int row = 0; row < 6; row++) {
            LinearLayout rowView = new LinearLayout(requireContext());
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            rowView.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, rowHeight));
            for (int col = 0; col < 7; col++) {
                LocalDate date = gridStart.plusDays(row * 7L + col);
                rowView.addView(createDayCell(date));
            }
            llCalendarGrid.addView(rowView);
        }
    }

    private View createDayCell(final LocalDate date) {
        final android.content.Context ctx = requireContext();
        float density = getResources().getDisplayMetrics().density;
        boolean inMonth = YearMonth.from(date).equals(displayedMonth);
        boolean isSelected = date.equals(selectedDate);
        boolean isToday = date.equals(DateUtils.today());
        List<Subscription> events = eventsByDate.get(date);
        int eventCount = events == null ? 0 : events.size();

        LinearLayout cell = new LinearLayout(ctx);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        cell.setLayoutParams(cellLp);
        cell.setClickable(true);
        cell.setFocusable(true);
        cell.setContentDescription(date.toString()
                + (eventCount > 0 ? "，" + eventCount + " 笔订阅到期" : "，无到期订阅"));
        // 点击水波纹；选中/今日的圆形高亮放在日期数字上，避免宽格子下背景椭圆变形
        TypedValue ripple = new TypedValue();
        if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,
                ripple, true)) {
            cell.setBackgroundResource(ripple.resourceId);
        }

        int circleSize = (int) (32 * density);
        TextView day = new TextView(ctx);
        day.setText(String.valueOf(date.getDayOfMonth()));
        day.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        day.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dayLp = new LinearLayout.LayoutParams(circleSize, circleSize);
        dayLp.topMargin = (int) (2 * density);
        day.setLayoutParams(dayLp);
        if (isSelected) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(ContextCompat.getColor(ctx, R.color.primary));
            day.setBackground(bg);
            day.setTextColor(ContextCompat.getColor(ctx, R.color.white));
            day.setTypeface(Typeface.DEFAULT_BOLD);
        } else if (isToday) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(ContextCompat.getColor(ctx, R.color.primary_light));
            bg.setStroke((int) Math.max(1, density), ContextCompat.getColor(ctx, R.color.primary));
            day.setBackground(bg);
            day.setTextColor(ContextCompat.getColor(ctx, R.color.primary));
            day.setTypeface(Typeface.DEFAULT_BOLD);
        } else if (inMonth) {
            day.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
        } else {
            day.setTextColor(ContextCompat.getColor(ctx, R.color.text_hint));
        }
        cell.addView(day);

        // 到期标记圆点：最多画 3 个，颜色区分有效（蓝紫）与待归档（橙色）
        LinearLayout dots = new LinearLayout(ctx);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) (8 * density));
        dotsLp.topMargin = (int) (2 * density);
        dots.setLayoutParams(dotsLp);
        if (events != null && !events.isEmpty()) {
            int maxDots = Math.min(events.size(), 3);
            int dotSize = (int) (5 * density);
            for (int i = 0; i < maxDots; i++) {
                Subscription s = events.get(i);
                View dot = new View(ctx);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dotSize, dotSize);
                dlp.setMargins((int) (1 * density), 0, (int) (1 * density), 0);
                dot.setLayoutParams(dlp);
                GradientDrawable oval = new GradientDrawable();
                oval.setShape(GradientDrawable.OVAL);
                oval.setColor(ContextCompat.getColor(ctx, s.isPendingArchive()
                        ? R.color.warning : R.color.primary));
                dot.setBackground(oval);
                dots.addView(dot);
            }
        }
        cell.addView(dots);

        cell.setOnClickListener(v -> onDateClicked(date));
        return cell;
    }

    private void onDateClicked(LocalDate date) {
        YearMonth dateMonth = YearMonth.from(date);
        if (!dateMonth.equals(displayedMonth)) {
            displayedMonth = dateMonth;
        }
        selectedDate = date;
        rebuild();
    }

    private void bindDayDetail() {
        final android.content.Context ctx = requireContext();
        float density = getResources().getDisplayMetrics().density;
        tvSelectedDate.setText(DateUtils.format(selectedDate) + " 到期项目");
        llSelectedList.removeAllViews();

        List<Subscription> list = eventsByDate.get(selectedDate);
        if (list == null || list.isEmpty()) {
            tvSelectedSummary.setText("当日无预计扣费");
            TextView empty = new TextView(ctx);
            empty.setText("这一天没有订阅到期。");
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            empty.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
            empty.setPadding(0, (int) (10 * density), 0, (int) (6 * density));
            llSelectedList.addView(empty);
            return;
        }

        double totalDisplay = 0.0;
        int pendingCount = 0;
        for (Subscription s : list) {
            totalDisplay += currencyManager.convertToDisplay(s.getPrice(), s.getCurrency());
            if (s.isPendingArchive()) {
                pendingCount++;
            }
        }
        String summary = "共 " + list.size() + " 笔"
                + (pendingCount > 0 ? "（其中待归档 " + pendingCount + " 笔）" : "")
                + " · 预计扣费 " + currencyManager.money(totalDisplay);
        tvSelectedSummary.setText(summary);

        for (Subscription s : list) {
            llSelectedList.addView(createSelectedRow(s, density));
        }
    }

    private View createSelectedRow(final Subscription s, float density) {
        final android.content.Context ctx = requireContext();
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, (int) (8 * density), 0, (int) (8 * density));
        row.setBackgroundResource(android.R.drawable.list_selector_background);
        row.setClickable(true);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        row.setLayoutParams(rowLp);

        LinearLayout texts = new LinearLayout(ctx);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        String plan = s.getPlan() == null ? "" : s.getPlan().trim();
        TextView name = new TextView(ctx);
        name.setText(s.getName() + (plan.isEmpty() ? "" : " · " + plan));
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        name.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary));
        name.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(name);

        TextView sub = new TextView(ctx);
        sub.setText(SubscriptionCalculator.cycleLabel(s.getCycleType(), s.getCycleValue())
                + " · 官方定价 " + currencyManager.moneyNative(s.getPrice(), s.getCurrency()));
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        sub.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary));
        sub.setPadding(0, (int) (2 * density), 0, 0);
        texts.addView(sub);
        row.addView(texts);

        LinearLayout right = new LinearLayout(ctx);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rightLp.setMarginStart((int) (8 * density));
        right.setLayoutParams(rightLp);

        boolean converted = !CurrencyManager.normalizeCode(s.getCurrency())
                .equals(currencyManager.getDisplayCurrency());
        TextView amount = new TextView(ctx);
        amount.setText((converted ? "≈ " : "") + currencyManager.moneyFrom(s.getPrice(), s.getCurrency()));
        amount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        amount.setTextColor(ContextCompat.getColor(ctx, R.color.primary));
        amount.setTypeface(Typeface.DEFAULT_BOLD);
        amount.setSingleLine(true);
        amount.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        right.addView(amount);

        TextView badge = new TextView(ctx);
        if (s.isPendingArchive()) {
            badge.setText("待归档");
            badge.setBackgroundResource(R.drawable.bg_badge_pending);
            badge.setTextColor(ContextCompat.getColor(ctx, R.color.warning_text));
        } else {
            badge.setText("有效");
            badge.setBackgroundResource(R.drawable.bg_badge_active);
            badge.setTextColor(ContextCompat.getColor(ctx, R.color.success_text));
        }
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding((int) (8 * density), (int) (2 * density),
                (int) (8 * density), (int) (2 * density));
        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        badgeLp.topMargin = (int) (2 * density);
        badge.setLayoutParams(badgeLp);
        right.addView(badge);
        row.addView(right);

        row.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), SubscriptionDetailActivity.class);
            intent.putExtra(SubscriptionDetailActivity.EXTRA_SUB_ID, s.getId());
            startActivity(intent);
        });
        return row;
    }
}
