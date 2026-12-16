package com.example.subscriptionmanager.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.manager.ReminderManager;
import com.example.subscriptionmanager.manager.SubscriptionManager;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.DateUtils;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.example.subscriptionmanager.util.SubscriptionCalculator;

import java.time.LocalDate;

/**
 * 订阅详情页：展示完整周期与费用信息，并提供续费、待归档、恢复保留、确认归档、编辑与删除操作。
 */
public class SubscriptionDetailActivity extends AppCompatActivity {

    public static final String EXTRA_SUB_ID = "extra_sub_id";

    private long subId;
    private SubscriptionManager manager;
    private CurrencyManager currencyManager;

    private TextView tvName, tvPlan, tvStatus, tvCategory, tvPrice, tvCycle;
    private TextView tvStart, tvEnd, tvRemaining, tvMonthly, tvYearly, tvRemindCount;
    private TextView tvArchivedAt, tvNote;
    private View layoutArchiveInfo, layoutNote;
    private View btnRenew, btnNoRenew, btnKeep, btnConfirmEnd, btnEdit, btnDelete;

    @Nullable
    private Subscription current;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);

        manager = SubscriptionManager.getInstance(this);
        currencyManager = CurrencyManager.getInstance(this);
        subId = getIntent().getLongExtra(EXTRA_SUB_ID, -1);
        if (subId <= 0) {
            finish();
            return;
        }

        bindViews();
        setupListeners();
    }

    private void bindViews() {
        tvName = findViewById(R.id.tvDetailName);
        tvPlan = findViewById(R.id.tvDetailPlan);
        tvStatus = findViewById(R.id.tvDetailStatus);
        tvCategory = findViewById(R.id.tvDetailCategory);
        tvPrice = findViewById(R.id.tvDetailPrice);
        tvCycle = findViewById(R.id.tvDetailCycle);
        tvStart = findViewById(R.id.tvDetailStart);
        tvEnd = findViewById(R.id.tvDetailEnd);
        tvRemaining = findViewById(R.id.tvDetailRemaining);
        tvMonthly = findViewById(R.id.tvDetailMonthly);
        tvYearly = findViewById(R.id.tvDetailYearly);
        tvRemindCount = findViewById(R.id.tvDetailRemindCount);
        tvArchivedAt = findViewById(R.id.tvDetailArchivedAt);
        tvNote = findViewById(R.id.tvDetailNote);
        layoutArchiveInfo = findViewById(R.id.layoutArchiveInfo);
        layoutNote = findViewById(R.id.layoutNote);

        btnRenew = findViewById(R.id.btnRenew);
        btnNoRenew = findViewById(R.id.btnNoRenew);
        btnKeep = findViewById(R.id.btnKeep);
        btnConfirmEnd = findViewById(R.id.btnConfirmEnd);
        btnEdit = findViewById(R.id.btnEdit);
        btnDelete = findViewById(R.id.btnDelete);
    }

    private void setupListeners() {
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        btnRenew.setOnClickListener(v -> {
            if (current == null) {
                return;
            }
            boolean ok = manager.renew(current.getId(), current.getEndDate());
            if (ok) {
                Toast.makeText(this, "已续费，订阅周期已推进", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "操作未执行（状态可能已变化）", Toast.LENGTH_SHORT).show();
            }
            refreshDetail();
        });

        btnNoRenew.setOnClickListener(v -> {
            if (current == null) {
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("不再续费")
                    .setMessage("选择后订阅将变为“待归档”，到期当天会再次提醒你确认。是否继续？")
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton("转为待归档", (dialog, which) -> {
                        boolean ok = manager.markPendingArchive(current.getId(), current.getEndDate());
                        if (ok) {
                            Toast.makeText(this, "已转为待归档，到期当天将再次提醒", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, "操作未执行（状态可能已变化）", Toast.LENGTH_SHORT).show();
                        }
                        refreshDetail();
                    })
                    .show();
        });

        btnKeep.setOnClickListener(v -> {
            if (current == null) {
                return;
            }
            boolean ok = manager.keepSubscription(current.getId(), current.getEndDate());
            if (ok) {
                Toast.makeText(this, "已撤销待归档并续费一期", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "操作未执行（状态可能已变化）", Toast.LENGTH_SHORT).show();
            }
            refreshDetail();
        });

        btnConfirmEnd.setOnClickListener(v -> {
            if (current == null) {
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("确认结束")
                    .setMessage("确认不再续费并立即归档该订阅？归档后不再计入月均支出与预算统计。\n\n提示：归档不会取消第三方平台的自动续费，请自行前往对应平台关闭。")
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton("确认归档", (dialog, which) -> {
                        boolean ok = manager.confirmArchive(current.getId());
                        if (ok) {
                            Toast.makeText(this, "订阅已归档，可在历史记录中查看", Toast.LENGTH_SHORT).show();
                        }
                        refreshDetail();
                    })
                    .show();
        });

        btnEdit.setOnClickListener(v -> {
            if (current == null || current.isArchived()) {
                return;
            }
            Intent intent = new Intent(this, AddEditSubscriptionActivity.class);
            intent.putExtra(AddEditSubscriptionActivity.EXTRA_SUB_ID, current.getId());
            startActivity(intent);
        });

        btnDelete.setOnClickListener(v -> confirmDelete());
    }

    /**
     * 删除前二次确认。
     */
    private void confirmDelete() {
        if (current == null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("确认删除")
                .setMessage("删除后该订阅记录（含历史数据）将被永久移除，且无法恢复。确定要删除吗？")
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton("删除", (dialog, which) -> {
                    long id = current.getId();
                    manager.deleteSubscription(id);
                    ReminderManager.cancelNotification(this, id);
                    Toast.makeText(this, "订阅已删除", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDetail();
    }

    private void refreshDetail() {
        current = manager.getById(subId);
        if (current == null) {
            Toast.makeText(this, "订阅记录不存在", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        Subscription s = current;
        tvName.setText(s.getName());
        String plan = s.getPlan() == null ? "" : s.getPlan().trim();
        tvPlan.setText("档位：" + (plan.isEmpty() ? "未填写" : plan));
        tvCategory.setText(s.getCategory() == null || s.getCategory().isEmpty() ? "其他" : s.getCategory());
        tvPrice.setText(currencyManager.moneyNative(s.getPrice(), s.getCurrency()));
        tvCycle.setText("/ " + SubscriptionCalculator.cycleLabel(s.getCycleType(), s.getCycleValue()));
        tvStart.setText(s.getStartDate());
        tvEnd.setText(s.getEndDate());
        double monthlyDisplay = currencyManager.monthlyCostOf(s);
        tvMonthly.setText(currencyManager.money(monthlyDisplay));
        tvYearly.setText(currencyManager.money(monthlyDisplay * 12.0));
        tvRemindCount.setText(String.valueOf(s.getRemindCount()));

        // 状态徽章
        if (s.isPendingArchive()) {
            tvStatus.setText("待归档");
            tvStatus.setBackgroundResource(R.drawable.bg_badge_pending);
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.warning_text));
        } else if (s.isArchived()) {
            tvStatus.setText("已归档");
            tvStatus.setBackgroundResource(R.drawable.bg_badge_archived);
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.archived_text));
        } else {
            tvStatus.setText("有效");
            tvStatus.setBackgroundResource(R.drawable.bg_badge_active);
            tvStatus.setTextColor(ContextCompat.getColor(this, R.color.success_text));
        }

        // 剩余天数描述
        tvRemaining.setText(buildRemainingText(s));

        // 归档信息
        if (s.isArchived()) {
            layoutArchiveInfo.setVisibility(View.VISIBLE);
            String archivedAt = s.getArchivedAt() == null || s.getArchivedAt().isEmpty() ? "-" : s.getArchivedAt();
            tvArchivedAt.setText(archivedAt);
        } else {
            layoutArchiveInfo.setVisibility(View.GONE);
        }

        // 备注
        if (s.getNote() != null && !s.getNote().trim().isEmpty()) {
            layoutNote.setVisibility(View.VISIBLE);
            tvNote.setText(s.getNote().trim());
        } else {
            layoutNote.setVisibility(View.GONE);
        }

        // 按钮可见性
        if (s.isArchived()) {
            btnRenew.setVisibility(View.GONE);
            btnNoRenew.setVisibility(View.GONE);
            btnKeep.setVisibility(View.GONE);
            btnConfirmEnd.setVisibility(View.GONE);
            btnEdit.setVisibility(View.GONE);
            btnDelete.setVisibility(View.VISIBLE);
        } else if (s.isPendingArchive()) {
            btnRenew.setVisibility(View.GONE);
            btnNoRenew.setVisibility(View.GONE);
            btnKeep.setVisibility(View.VISIBLE);
            btnConfirmEnd.setVisibility(View.VISIBLE);
            btnEdit.setVisibility(View.VISIBLE);
            btnDelete.setVisibility(View.VISIBLE);
        } else {
            btnRenew.setVisibility(View.VISIBLE);
            btnNoRenew.setVisibility(View.VISIBLE);
            btnKeep.setVisibility(View.GONE);
            btnConfirmEnd.setVisibility(View.GONE);
            btnEdit.setVisibility(View.VISIBLE);
            btnDelete.setVisibility(View.VISIBLE);
        }
    }

    private String buildRemainingText(Subscription s) {
        if (s.isArchived()) {
            return "已归档（原到期日 " + s.getEndDate() + "）";
        }
        LocalDate end = DateUtils.parseDate(s.getEndDate());
        if (end == null) {
            return "-";
        }
        long days = SubscriptionCalculator.remainingDays(s);
        String base;
        if (days > 0) {
            base = "剩余 " + days + " 天";
        } else if (days == 0) {
            base = "今天到期";
        } else {
            base = "已到期 " + (-days) + " 天";
        }
        if (s.isPendingArchive()) {
            base += " · 待归档，到期后自动归档";
        }
        return base;
    }
}
