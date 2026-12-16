package com.example.subscriptionmanager.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.manager.BudgetManager;
import com.example.subscriptionmanager.manager.SubscriptionManager;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.CurrencyManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 历史记录：展示已归档订阅，支持按名称搜索、按分类筛选并查看详情。
 */
public class HistoryFragment extends Fragment implements Refreshable {

    private SubscriptionManager subscriptionManager;
    private BudgetManager budgetManager;
    private CurrencyManager currencyManager;
    private SubscriptionAdapter adapter;
    private EditText etSearch;
    private Spinner spFilter;
    private TextView tvSummary;
    private TextView tvEmpty;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        subscriptionManager = SubscriptionManager.getInstance(requireContext());
        budgetManager = new BudgetManager(requireContext());
        currencyManager = CurrencyManager.getInstance(requireContext());

        etSearch = view.findViewById(R.id.etSearch);
        spFilter = view.findViewById(R.id.spFilter);
        tvSummary = view.findViewById(R.id.tvHistorySummary);
        tvEmpty = view.findViewById(R.id.tvEmptyHistory);

        RecyclerView recyclerView = view.findViewById(R.id.rvHistory);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new SubscriptionAdapter(requireContext(), true, new SubscriptionAdapter.Listener() {
            @Override
            public void onItemClick(Subscription subscription) {
                Intent intent = new Intent(requireContext(), SubscriptionDetailActivity.class);
                intent.putExtra(SubscriptionDetailActivity.EXTRA_SUB_ID, subscription.getId());
                startActivity(intent);
            }

            @Override
            public void onEditClick(Subscription subscription) {
                // 已归档记录不可编辑
            }
        });
        recyclerView.setAdapter(adapter);

        // 分类筛选下拉框
        List<String> filterOptions = new ArrayList<>();
        filterOptions.add("全部分类");
        filterOptions.addAll(Subscription.CATEGORIES);
        ArrayAdapter<String> filterAdapter = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_spinner_item, filterOptions);
        filterAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spFilter.setAdapter(filterAdapter);
        spFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                refreshList();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshList();
            }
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
        List<Subscription> allArchived = subscriptionManager.getDao().getArchived(null, null);
        tvSummary.setText("已归档 " + allArchived.size() + " 条 · 历史累计支出 "
                + currencyManager.money(budgetManager.getHistoricalSpend()));
        refreshList();
    }

    private void refreshList() {
        if (adapter == null || etSearch == null || spFilter == null || tvEmpty == null) {
            return;
        }
        String keyword = etSearch.getText().toString();
        String category = null;
        int pos = spFilter.getSelectedItemPosition();
        if (pos > 0 && pos - 1 < Subscription.CATEGORIES.size()) {
            category = Subscription.CATEGORIES.get(pos - 1);
        }
        List<Subscription> list = subscriptionManager.getDao().getArchived(keyword, category);
        adapter.setData(list);
        boolean filtering = (keyword != null && !keyword.trim().isEmpty()) || category != null;
        tvEmpty.setText(filtering ? "没有符合条件的归档记录" : "暂无归档记录");
        tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
    }
}
