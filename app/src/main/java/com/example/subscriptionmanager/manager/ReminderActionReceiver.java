package com.example.subscriptionmanager.manager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.example.subscriptionmanager.model.Subscription;

/**
 * 处理通知栏上的操作按钮：
 * 继续续费 / 不再续费 / 确认结束 / 继续保留。
 *
 * 所有操作都携带通知生成时的 expectedEndDate，由 SubscriptionManager 做幂等校验，
 * 重复点击不会重复推进订阅周期。
 */
public class ReminderActionReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        long subId = intent.getLongExtra(ReminderManager.EXTRA_SUB_ID, -1);
        String expectedEnd = intent.getStringExtra(ReminderManager.EXTRA_EXPECTED_END);
        if (subId <= 0) {
            return;
        }
        Context app = context.getApplicationContext();
        SubscriptionManager manager = SubscriptionManager.getInstance(app);

        if (ReminderManager.ACTION_RENEW.equals(action)) {
            // 继续续费：推进一个周期
            manager.renew(subId, expectedEnd);
        } else if (ReminderManager.ACTION_NO_RENEW.equals(action)) {
            // 不再续费：进入待归档，等待到期当天第二次提醒
            manager.markPendingArchive(subId, expectedEnd);
        } else if (ReminderManager.ACTION_CONFIRM_END.equals(action)) {
            // 确认结束：归档
            Subscription s = manager.getById(subId);
            if (s != null && s.isPendingArchive()) {
                manager.confirmArchive(subId);
            }
        } else if (ReminderManager.ACTION_KEEP.equals(action)) {
            // 继续保留：撤销待归档并推进一个周期
            manager.keepSubscription(subId, expectedEnd);
        }

        // 操作后关闭该订阅的通知
        ReminderManager.cancelNotification(app, subId);

        // 通知前台页面刷新（如果应用正打开着）
        Intent changed = new Intent(ReminderManager.ACTION_DATA_CHANGED);
        changed.setPackage(app.getPackageName());
        app.sendBroadcast(changed);
    }
}
