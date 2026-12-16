package com.example.subscriptionmanager.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.manager.BudgetManager;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.example.subscriptionmanager.util.FormatUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 设置页面：显示货币（系统语言自动识别 / 手动切换）、实时汇率刷新与月度预算设置。
 */
public class SettingsActivity extends AppCompatActivity {

    private BudgetManager budgetManager;
    private CurrencyManager currencyManager;
    private List<String> currencyCodes;

    private EditText etBudget;
    private TextView tvCurrentSpend;
    private TextView tvSystemLocale;
    private TextView tvDetectedCurrency;
    private TextView tvRateInfo;
    private TextView tvBudgetLabel;
    private Spinner spCurrency;
    private View btnRefreshRates;

    private boolean bindingCurrency;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        budgetManager = new BudgetManager(this);
        currencyManager = CurrencyManager.getInstance(this);
        currencyCodes = CurrencyManager.supportedCodes();

        etBudget = findViewById(R.id.etBudget);
        tvCurrentSpend = findViewById(R.id.tvCurrentSpend);
        tvSystemLocale = findViewById(R.id.tvSystemLocale);
        tvDetectedCurrency = findViewById(R.id.tvDetectedCurrency);
        tvRateInfo = findViewById(R.id.tvRateInfo);
        tvBudgetLabel = findViewById(R.id.tvBudgetLabel);
        spCurrency = findViewById(R.id.spCurrency);
        btnRefreshRates = findViewById(R.id.btnRefreshRates);

        setupCurrencySpinner();
        bindCurrencyState();

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnSave).setOnClickListener(v -> saveBudget());
        btnRefreshRates.setOnClickListener(v -> refreshRates());
        findViewById(R.id.btnClear).setOnClickListener(v -> {
            budgetManager.setMonthlyBudget(0);
            Toast.makeText(this, "已清除预算设置", Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    private void setupCurrencySpinner() {
        List<String> options = new ArrayList<>();
        String detected = CurrencyManager.currencyDisplayLabel(currencyManager.detectSystemCurrency());
        options.add("跟随系统语言（自动：" + detected + "）");
        for (String code : currencyCodes) {
            options.add(CurrencyManager.currencyDisplayLabel(code));
        }
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spCurrency.setAdapter(adapter);

        spCurrency.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (bindingCurrency) {
                    return;
                }
                if (position == 0) {
                    if (currencyManager.isAutoCurrency()) {
                        return;
                    }
                    currencyManager.setDisplayCurrency(CurrencyManager.AUTO);
                } else if (position - 1 < currencyCodes.size()) {
                    String code = currencyCodes.get(position - 1);
                    if (!currencyManager.isAutoCurrency() && code.equals(currencyManager.getDisplayCurrency())) {
                        return;
                    }
                    currencyManager.setDisplayCurrency(code);
                } else {
                    return;
                }
                bindCurrencyState();
                Toast.makeText(SettingsActivity.this,
                        "显示货币已切换为 " + currencyManager.getDisplayCurrency(),
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
    }

    /** 根据当前显示货币更新所有与货币相关的文案、拉取选择项与预算输入框。 */
    private void bindCurrencyState() {
        bindingCurrency = true;
        int selection = 0;
        if (!currencyManager.isAutoCurrency()) {
            int idx = currencyCodes.indexOf(currencyManager.getDisplayCurrency());
            if (idx >= 0) {
                selection = idx + 1;
            }
        }
        if (spCurrency.getSelectedItemPosition() != selection) {
            spCurrency.setSelection(selection);
        }
        bindingCurrency = false;

        String displayCode = currencyManager.getDisplayCurrency();
        String detectedCode = currencyManager.detectSystemCurrency();

        tvSystemLocale.setText("系统语言：" + currencyManager.getSystemLocaleText());
        tvDetectedCurrency.setText("系统语言自动识别货币：" + CurrencyManager.currencyDisplayLabel(detectedCode)
                + (currencyManager.isAutoCurrency() ? "（当前正在使用）" : "（已手动切换为 " + displayCode + "）"));
        tvRateInfo.setText("当前显示货币：" + CurrencyManager.currencyDisplayLabel(displayCode)
                + "\n" + currencyManager.getRateSummary());
        tvBudgetLabel.setText("每月订阅预算（" + CurrencyManager.currencySymbol(displayCode)
                + " " + displayCode + "）");
        tvCurrentSpend.setText("当前有效订阅月均支出：" + currencyManager.money(budgetManager.getMonthlyTotal()));

        double budgetDisplay = budgetManager.getMonthlyBudget();
        if (budgetDisplay > 0) {
            String text = FormatUtils.plainNumber(Math.round(budgetDisplay * 100.0) / 100.0);
            etBudget.setText(text);
            etBudget.setSelection(etBudget.getText().length());
        } else {
            etBudget.setText("");
        }
    }

    private void refreshRates() {
        if (currencyManager.isRefreshing()) {
            Toast.makeText(this, "正在刷新汇率，请稍候", Toast.LENGTH_SHORT).show();
            return;
        }
        btnRefreshRates.setEnabled(false);
        Toast.makeText(this, "正在联网刷新实时汇率…", Toast.LENGTH_SHORT).show();
        currencyManager.refreshRates((success, message) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            btnRefreshRates.setEnabled(true);
            bindCurrencyState();
            Toast.makeText(SettingsActivity.this, message, Toast.LENGTH_SHORT).show();
        });
    }

    private void saveBudget() {
        String text = etBudget.getText().toString().trim();
        double budget = 0;
        if (!text.isEmpty()) {
            try {
                budget = Double.parseDouble(text);
            } catch (NumberFormatException e) {
                etBudget.setError("请输入有效的预算金额");
                return;
            }
            if (Double.isNaN(budget) || Double.isInfinite(budget) || budget < 0) {
                etBudget.setError("预算金额不能为负数");
                return;
            }
            if (budget > 100000000) {
                etBudget.setError("预算金额过大，请输入 100000000 以内的数值");
                return;
            }
        }
        // 输入的是当前显示货币金额，BudgetManager 内部会换算成基准货币保存
        budgetManager.setMonthlyBudget(budget);
        Toast.makeText(this, budget > 0 ? "月度预算已保存" : "已清除预算设置", Toast.LENGTH_SHORT).show();
        finish();
    }
}
