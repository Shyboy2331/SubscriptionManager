package com.example.subscriptionmanager.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.example.subscriptionmanager.util.SubscriptionCalculator;

import java.util.ArrayList;
import java.util.List;

/**
 * 订阅列表适配器，同时用于“订阅管理”（当前订阅）与“历史记录”（已归档订阅）。
 */
public class SubscriptionAdapter extends RecyclerView.Adapter<SubscriptionAdapter.VH> {

    public interface Listener {
        void onItemClick(Subscription subscription);

        void onEditClick(Subscription subscription);
    }

    private final Context context;
    private final CurrencyManager currencyManager;
    private final boolean archivedMode;
    private final Listener listener;
    private final List<Subscription> data = new ArrayList<>();

    public SubscriptionAdapter(Context context, boolean archivedMode, Listener listener) {
        this.context = context;
        this.currencyManager = CurrencyManager.getInstance(context);
        this.archivedMode = archivedMode;
        this.listener = listener;
    }

    public void setData(List<Subscription> list) {
        data.clear();
        if (list != null) {
            data.addAll(list);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_subscription, parent, false);
        return new VH(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        final Subscription s = data.get(position);
        holder.tvName.setText(s.getName());

        String plan = s.getPlan() == null ? "" : s.getPlan().trim();
        holder.tvPlan.setText("档位：" + (plan.isEmpty() ? "未填写" : plan));

        holder.tvPrice.setText(currencyManager.moneyNative(s.getPrice(), s.getCurrency()) + " / "
                + SubscriptionCalculator.cycleLabel(s.getCycleType(), s.getCycleValue()));
        holder.tvMonthly.setText("月均 " + currencyManager.money(currencyManager.monthlyCostOf(s)));

        if (archivedMode) {
            holder.tvDate.setText("周期：" + s.getStartDate() + " ~ " + s.getEndDate());
        } else if (s.isPendingArchive()) {
            holder.tvDate.setText("到期日：" + s.getEndDate() + "（到期后自动归档）");
        } else {
            holder.tvDate.setText("下次到期：" + s.getEndDate());
        }

        String category = s.getCategory() == null || s.getCategory().trim().isEmpty() ? "其他" : s.getCategory();
        holder.tvCategory.setText(category);

        bindStatus(holder.tvStatus, s.getStatus());

        if (archivedMode) {
            holder.btnEdit.setVisibility(View.GONE);
        } else {
            holder.btnEdit.setVisibility(View.VISIBLE);
            holder.btnEdit.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (listener != null) {
                        listener.onEditClick(s);
                    }
                }
            });
        }
        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onItemClick(s);
                }
            }
        });
    }

    private void bindStatus(TextView tv, String status) {
        if (Subscription.STATUS_PENDING_ARCHIVE.equals(status)) {
            tv.setText("待归档");
            tv.setBackgroundResource(R.drawable.bg_badge_pending);
            tv.setTextColor(ContextCompat.getColor(context, R.color.warning_text));
        } else if (Subscription.STATUS_ARCHIVED.equals(status)) {
            tv.setText("已归档");
            tv.setBackgroundResource(R.drawable.bg_badge_archived);
            tv.setTextColor(ContextCompat.getColor(context, R.color.archived_text));
        } else {
            tv.setText("有效");
            tv.setBackgroundResource(R.drawable.bg_badge_active);
            tv.setTextColor(ContextCompat.getColor(context, R.color.success_text));
        }
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView tvName;
        final TextView tvPlan;
        final TextView tvPrice;
        final TextView tvMonthly;
        final TextView tvDate;
        final TextView tvCategory;
        final TextView tvStatus;
        final ImageButton btnEdit;

        VH(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvName);
            tvPlan = itemView.findViewById(R.id.tvPlan);
            tvPrice = itemView.findViewById(R.id.tvPrice);
            tvMonthly = itemView.findViewById(R.id.tvMonthly);
            tvDate = itemView.findViewById(R.id.tvDate);
            tvCategory = itemView.findViewById(R.id.tvCategory);
            tvStatus = itemView.findViewById(R.id.tvStatus);
            btnEdit = itemView.findViewById(R.id.btnEdit);
        }
    }
}
