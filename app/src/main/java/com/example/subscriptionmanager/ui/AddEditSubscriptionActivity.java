package com.example.subscriptionmanager.ui;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.manager.SubscriptionManager;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.DateUtils;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.example.subscriptionmanager.util.FormatUtils;
import com.example.subscriptionmanager.util.SubscriptionCalculator;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/**
 * 添加 / 编辑订阅页面。根据开始日期与周期实时预览到期日期、月均费用与年度费用。
 */
public class AddEditSubscriptionActivity extends AppCompatActivity {

    public static final String EXTRA_SUB_ID = "extra_edit_sub_id";

    private static final String[] CYCLE_LABELS = {
            "月付（1 个月）", "季付（3 个月）", "半年付（6 个月）", "年付（12 个月）", "自定义（按天）"
    };
    private static final String[] CYCLE_VALUES = {
            Subscription.CYCLE_MONTHLY,
            Subscription.CYCLE_QUARTERLY,
            Subscription.CYCLE_HALF_YEARLY,
            Subscription.CYCLE_YEARLY,
            Subscription.CYCLE_CUSTOM
    };

    private long editId;
    private Subscription existing;
    private SubscriptionManager manager;
    private CurrencyManager currencyManager;
    private List<String> currencyCodes;

    private TextView tvTitle;
    private EditText etName;
    private EditText etPlan;
    private EditText etPrice;
    private Spinner spCurrency;
    private Spinner spCycle;
    private LinearLayout layoutCustomDays;
    private EditText etCycleDays;
    private TextView tvStartDate;
    private Spinner spCategory;
    private EditText etNote;
    private TextView tvPreview;

    private LocalDate startDate;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_edit);

        manager = SubscriptionManager.getInstance(this);
        currencyManager = CurrencyManager.getInstance(this);
        currencyCodes = CurrencyManager.supportedCodes();
        editId = getIntent().getLongExtra(EXTRA_SUB_ID, 0);
        startDate = DateUtils.today();

        bindViews();
        setupSpinners();
        setupListeners();

        if (editId > 0) {
            loadExisting();
        } else {
            int defaultCurrency = currencyCodes.indexOf(currencyManager.getDisplayCurrency());
            spCurrency.setSelection(defaultCurrency >= 0 ? defaultCurrency : 0);
            tvStartDate.setText(DateUtils.format(startDate));
            updatePreview();
        }
    }

    private void bindViews() {
        tvTitle = findViewById(R.id.tvTitle);
        etName = findViewById(R.id.etName);
        etPlan = findViewById(R.id.etPlan);
        etPrice = findViewById(R.id.etPrice);
        spCurrency = findViewById(R.id.spCurrency);
        spCycle = findViewById(R.id.spCycle);
        layoutCustomDays = findViewById(R.id.layoutCustomDays);
        etCycleDays = findViewById(R.id.etCycleDays);
        tvStartDate = findViewById(R.id.tvStartDate);
        spCategory = findViewById(R.id.spCategory);
        etNote = findViewById(R.id.etNote);
        tvPreview = findViewById(R.id.tvPreview);
    }

    private void setupSpinners() {
        ArrayAdapter<String> cycleAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, CYCLE_LABELS);
        cycleAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCycle.setAdapter(cycleAdapter);

        ArrayAdapter<String> categoryAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, Subscription.CATEGORIES);
        categoryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCategory.setAdapter(categoryAdapter);

        java.util.ArrayList<String> currencyLabels = new java.util.ArrayList<>();
        for (String code : currencyCodes) {
            currencyLabels.add(CurrencyManager.currencyDisplayLabel(code));
        }
        ArrayAdapter<String> currencyAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, currencyLabels);
        currencyAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCurrency.setAdapter(currencyAdapter);
    }

    private void setupListeners() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        tvStartDate.setOnClickListener(v -> showDatePicker());

        spCurrency.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updatePreview();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        spCycle.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                boolean custom = Subscription.CYCLE_CUSTOM.equals(CYCLE_VALUES[position]);
                layoutCustomDays.setVisibility(custom ? View.VISIBLE : View.GONE);
                updatePreview();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updatePreview();
            }
        };
        etPrice.addTextChangedListener(watcher);
        etCycleDays.addTextChangedListener(watcher);

        findViewById(R.id.btnSave).setOnClickListener(v -> save());
    }

    private void loadExisting() {
        existing = manager.getById(editId);
        if (existing == null) {
            Toast.makeText(this, "订阅记录不存在", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        if (existing.isArchived()) {
            Toast.makeText(this, "已归档的订阅不可编辑", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        tvTitle.setText(R.string.edit_subscription);
        etName.setText(existing.getName());
        etPlan.setText(existing.getPlan());
        etPrice.setText(FormatUtils.plainNumber(existing.getPrice()));
        String existingCurrency = CurrencyManager.normalizeCode(existing.getCurrency());
        int currencyIndex = currencyCodes.indexOf(existingCurrency);
        if (currencyIndex < 0) {
            currencyIndex = currencyCodes.indexOf(CurrencyManager.BASE_CURRENCY);
        }
        spCurrency.setSelection(Math.max(currencyIndex, 0));

        int cycleIndex = indexOf(CYCLE_VALUES, existing.getCycleType());
        if (cycleIndex < 0) {
            cycleIndex = 0;
        }
        spCycle.setSelection(cycleIndex);
        if (Subscription.CYCLE_CUSTOM.equals(existing.getCycleType())) {
            etCycleDays.setText(String.valueOf(existing.getCycleValue()));
        }
        layoutCustomDays.setVisibility(Subscription.CYCLE_CUSTOM.equals(existing.getCycleType())
                ? View.VISIBLE : View.GONE);

        int categoryIndex = Subscription.CATEGORIES.indexOf(existing.getCategory());
        if (categoryIndex >= 0) {
            spCategory.setSelection(categoryIndex);
        }
        etNote.setText(existing.getNote());

        LocalDate parsedStart = DateUtils.parseDate(existing.getStartDate());
        if (parsedStart != null) {
            startDate = parsedStart;
        }
        tvStartDate.setText(DateUtils.format(startDate));
        updatePreview();
    }

    private int indexOf(String[] array, String value) {
        for (int i = 0; i < array.length; i++) {
            if (array[i].equals(value)) {
                return i;
            }
        }
        return -1;
    }

    private void showDatePicker() {
        LocalDate base = startDate != null ? startDate : DateUtils.today();
        DatePickerDialog dialog = new DatePickerDialog(this,
                (view, year, month, dayOfMonth) -> {
                    startDate = LocalDate.of(year, month + 1, dayOfMonth);
                    tvStartDate.setText(DateUtils.format(startDate));
                    updatePreview();
                },
                base.getYear(), base.getMonthValue() - 1, base.getDayOfMonth());
        dialog.show();
    }

    private String selectedCurrency() {
        int pos = spCurrency.getSelectedItemPosition();
        if (pos < 0 || pos >= currencyCodes.size()) {
            return currencyManager.getDisplayCurrency();
        }
        return currencyCodes.get(pos);
    }

    private String selectedCycleType() {
        int pos = spCycle.getSelectedItemPosition();
        if (pos < 0 || pos >= CYCLE_VALUES.length) {
            pos = 0;
        }
        return CYCLE_VALUES[pos];
    }

    /**
     * 实时计算并展示到期日期、月均费用与年度费用。
     */
    private void updatePreview() {
        if (tvPreview == null || layoutCustomDays == null) {
            return;
        }
        String cycleType = selectedCycleType();
        boolean custom = Subscription.CYCLE_CUSTOM.equals(cycleType);
        layoutCustomDays.setVisibility(custom ? View.VISIBLE : View.GONE);

        Double price = parsePrice(etPrice.getText().toString());
        Integer days = parsePositiveInt(etCycleDays.getText().toString());
        boolean validCustom = !custom || (days != null && days > 0 && days <= 3650);
        if (price == null || price < 0 || startDate == null || !validCustom) {
            tvPreview.setText("填写价格和开始日期后自动计算到期日期与月均费用");
            return;
        }
        int cycleValue = custom ? days : 0;
        LocalDate end = SubscriptionCalculator.calculateInitialEndDate(startDate, cycleType, cycleValue);
        if (end == null) {
            tvPreview.setText("日期无效，请检查开始日期与周期");
            return;
        }
        String currency = selectedCurrency();
        String displayCurrency = currencyManager.getDisplayCurrency();
        double monthlyDisplay = currencyManager.monthlyCostOf(price, currency, cycleType, cycleValue);
        StringBuilder preview = new StringBuilder();
        preview.append("预计到期日期：").append(DateUtils.format(end));
        preview.append("\n官方定价：").append(CurrencyManager.formatAmount(price, currency))
                .append(" / ").append(SubscriptionCalculator.cycleLabel(cycleType, cycleValue));
        if (!currency.equals(displayCurrency)) {
            double nativeMonthly = SubscriptionCalculator.monthlyCost(cycleType, cycleValue, price);
            preview.append("（月均 ").append(CurrencyManager.formatAmount(nativeMonthly, currency)).append("）");
        }
        preview.append("\n换算为 ").append(displayCurrency).append("：月均 ")
                .append(currencyManager.money(monthlyDisplay))
                .append("　年度预计：").append(currencyManager.money(monthlyDisplay * 12));
        if (!currency.equals(displayCurrency)) {
            preview.append(String.format(Locale.CHINA, "\n参考汇率：1 %s ≈ %.4f %s",
                    currency, currencyManager.convert(1.0, currency, displayCurrency), displayCurrency));
        }
        tvPreview.setText(preview.toString());
    }

    private void save() {
        String name = etName.getText().toString().trim();
        if (name.isEmpty()) {
            etName.setError("请输入订阅名称");
            etName.requestFocus();
            return;
        }
        String plan = etPlan.getText().toString().trim();
        Double price = parsePrice(etPrice.getText().toString());
        if (price == null || price <= 0) {
            etPrice.setError("请输入大于 0 的订阅价格");
            etPrice.requestFocus();
            return;
        }
        String cycleType = selectedCycleType();
        int cycleValue = 0;
        if (Subscription.CYCLE_CUSTOM.equals(cycleType)) {
            Integer days = parsePositiveInt(etCycleDays.getText().toString());
            if (days == null || days <= 0 || days > 3650) {
                etCycleDays.setError("自定义周期天数需在 1~3650 之间");
                etCycleDays.requestFocus();
                return;
            }
            cycleValue = days;
        }
        if (startDate == null) {
            Toast.makeText(this, "开始日期无效，请重新选择", Toast.LENGTH_SHORT).show();
            return;
        }
        int categoryPos = spCategory.getSelectedItemPosition();
        if (categoryPos < 0 || categoryPos >= Subscription.CATEGORIES.size()) {
            categoryPos = Subscription.CATEGORIES.size() - 1;
        }
        String category = Subscription.CATEGORIES.get(categoryPos);
        String note = etNote.getText().toString().trim();

        boolean isEdit = existing != null;
        Subscription target = isEdit ? existing.copy() : new Subscription();
        target.setName(name);
        target.setPlan(plan);
        target.setPrice(price);
        target.setCurrency(selectedCurrency());
        target.setCycleType(cycleType);
        target.setCycleValue(cycleValue);
        target.setStartDate(DateUtils.format(startDate));
        target.setCategory(category);
        target.setNote(note);

        if (isEdit) {
            boolean ok = manager.updateSubscription(target);
            if (!ok) {
                Toast.makeText(this, "保存失败，请检查输入", Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(this, "修改已保存", Toast.LENGTH_SHORT).show();
        } else {
            long id = manager.addSubscription(target);
            if (id <= 0) {
                Toast.makeText(this, "保存失败，请检查输入", Toast.LENGTH_SHORT).show();
                return;
            }
            Toast.makeText(this, "订阅已添加，已安排到期前 3 天提醒", Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    /**
     * 解析价格，空字符串或非法数字返回 null。
     */
    private Double parsePrice(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            double value = Double.parseDouble(trimmed);
            if (Double.isNaN(value) || Double.isInfinite(value)) {
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parsePositiveInt(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            return Integer.parseInt(trimmed);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
