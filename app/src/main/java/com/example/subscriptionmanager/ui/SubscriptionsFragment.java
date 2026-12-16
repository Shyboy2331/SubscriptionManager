package com.example.subscriptionmanager.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.manager.SubscriptionManager;
import com.example.subscriptionmanager.model.Subscription;

import java.util.List;

/**
 * 订阅管理：展示所有当前有效订阅（含待归档），支持新增、编辑、查看详情、删除（在详情页二次确认）。
 */
public class SubscriptionsFragment extends Fragment implements Refreshable {

    private SubscriptionManager subscriptionManager;
    private SubscriptionAdapter adapter;
    private TextView tvCount;
    private TextView tvEmpty;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_subscriptions, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        subscriptionManager = SubscriptionManager.getInstance(requireContext());
        tvCount = view.findViewById(R.id.tvCount);
        tvEmpty = view.findViewById(R.id.tvEmpty);

        RecyclerView recyclerView = view.findViewById(R.id.rvSubscriptions);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new SubscriptionAdapter(requireContext(), false, new SubscriptionAdapter.Listener() {
            @Override
            public void onItemClick(Subscription subscription) {
                openDetail(subscription.getId());
            }

            @Override
            public void onEditClick(Subscription subscription) {
                openEdit(subscription.getId());
            }
        });
        recyclerView.setAdapter(adapter);

        view.findViewById(R.id.btnAdd).setOnClickListener(v ->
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
        List<Subscription> list = subscriptionManager.getDao().getCurrent();
        adapter.setData(list);
        int pendingCount = 0;
        for (Subscription s : list) {
            if (s.isPendingArchive()) {
                pendingCount++;
            }
        }
        String countText = "共 " + list.size() + " 个当前订阅";
        if (pendingCount > 0) {
            countText += "（其中 " + pendingCount + " 个待归档）";
        }
        tvCount.setText(countText);
        tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openDetail(long id) {
        Intent intent = new Intent(requireContext(), SubscriptionDetailActivity.class);
        intent.putExtra(SubscriptionDetailActivity.EXTRA_SUB_ID, id);
        startActivity(intent);
    }

    private void openEdit(long id) {
        Intent intent = new Intent(requireContext(), AddEditSubscriptionActivity.class);
        intent.putExtra(AddEditSubscriptionActivity.EXTRA_SUB_ID, id);
        startActivity(intent);
    }
}
