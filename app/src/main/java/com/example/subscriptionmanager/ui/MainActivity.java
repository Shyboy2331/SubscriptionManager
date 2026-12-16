package com.example.subscriptionmanager.ui;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.manager.ReminderManager;
import com.example.subscriptionmanager.manager.SubscriptionManager;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * 主页面：底部导航 + 五个 Fragment 容器（首页 / 订阅管理 / 订阅日历 / 费用分析 / 历史记录）。
 */
public class MainActivity extends AppCompatActivity {

    private static final String KEY_NAV_ID = "key_nav_id";

    private int currentNavId = R.id.nav_home;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                // 无论是否授权，页面照常展示；未授权时通知不会弹出，但页面内仍可见到期状态
            });

    private final BroadcastReceiver dataChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshCurrentFragment();
        }
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        ReminderManager.ensureNotificationChannel(this);
        // 启动时若汇率缓存缺失或超过有效期，后台联网刷新实时汇率
        CurrencyManager.getInstance(this).refreshRatesIfStale();

        BottomNavigationView bottomNav = findViewById(R.id.bottom_nav);
        if (savedInstanceState != null) {
            currentNavId = savedInstanceState.getInt(KEY_NAV_ID, R.id.nav_home);
        }

        bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id != currentNavId) {
                currentNavId = id;
                showFragment(id);
            }
            return true;
        });

        if (savedInstanceState == null) {
            showFragment(R.id.nav_home);
        } else {
            // 重建时恢复当前 Tab
            bottomNav.setSelectedItemId(currentNavId);
            if (getSupportFragmentManager().findFragmentById(R.id.fragment_container) == null) {
                showFragment(currentNavId);
            }
        }

        requestNotificationPermissionIfNeeded();
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }

    private void showFragment(int navId) {
        Fragment fragment;
        String tag;
        if (navId == R.id.nav_subscriptions) {
            fragment = new SubscriptionsFragment();
            tag = "subscriptions";
        } else if (navId == R.id.nav_calendar) {
            fragment = new CalendarFragment();
            tag = "calendar";
        } else if (navId == R.id.nav_analysis) {
            fragment = new AnalysisFragment();
            tag = "analysis";
        } else if (navId == R.id.nav_history) {
            fragment = new HistoryFragment();
            tag = "history";
        } else {
            fragment = new HomeFragment();
            tag = "home";
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, fragment, tag)
                .commit();
    }

    private String tagForCurrentNav() {
        if (currentNavId == R.id.nav_subscriptions) {
            return "subscriptions";
        }
        if (currentNavId == R.id.nav_calendar) {
            return "calendar";
        }
        if (currentNavId == R.id.nav_analysis) {
            return "analysis";
        }
        if (currentNavId == R.id.nav_history) {
            return "history";
        }
        return "home";
    }

    private void refreshCurrentFragment() {
        Fragment fragment = getSupportFragmentManager().findFragmentByTag(tagForCurrentNav());
        if (fragment instanceof Refreshable) {
            ((Refreshable) fragment).refresh();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(ReminderManager.ACTION_DATA_CHANGED);
        filter.addAction(CurrencyManager.ACTION_CURRENCY_UPDATED);
        ContextCompat.registerReceiver(this, dataChangeReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @Override
    protected void onStop() {
        super.onStop();
        try {
            unregisterReceiver(dataChangeReceiver);
        } catch (IllegalArgumentException ignored) {
            // 未注册时忽略
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 启动检查：处理逾期待归档记录、恢复提醒任务
        SubscriptionManager.getInstance(this).performStartupCheck();
        refreshCurrentFragment();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_NAV_ID, currentNavId);
    }
}
