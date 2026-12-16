package com.example.subscriptionmanager.manager;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.DateUtils;

import java.time.LocalDate;

/**
 * 接收 AlarmManager 投递的到期提醒 / 自动归档广播，并展示对应通知。
 */
public class ReminderReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        long subId = intent.getLongExtra(ReminderManager.EXTRA_SUB_ID, -1);
        if (subId <= 0) {
            return;
        }
        Context app = context.getApplicationContext();
        SubscriptionManager manager = SubscriptionManager.getInstance(app);
        Subscription s = manager.getById(subId);
        if (s == null) {
            ReminderManager.cancelAll(app, subId);
            return;
        }

        if (ReminderManager.ACTION_FIRST_REMINDER.equals(action)) {
            handleFirstReminder(app, s);
        } else if (ReminderManager.ACTION_SECOND_REMINDER.equals(action)) {
            handleSecondReminder(app, s, manager);
        } else if (ReminderManager.ACTION_AUTO_ARCHIVE.equals(action)) {
            handleAutoArchive(app, s, manager);
        }
    }

    /**
     * 第一次提醒：只对 active 订阅、且当前日期处于 [到期日-3天, 到期日] 内生效。
     */
    private void handleFirstReminder(Context app, Subscription s) {
        if (!Subscription.STATUS_ACTIVE.equals(s.getStatus())) {
            return;
        }
        LocalDate end = DateUtils.parseDate(s.getEndDate());
        if (end == null) {
            return;
        }
        LocalDate today = DateUtils.today();
        if (end.isBefore(today)) {
            // 已逾期：转交启动检查处理（自动续费或归档），不再展示过期通知
            SubscriptionManager.getInstance(app).performStartupCheck();
            return;
        }
        if (today.isBefore(end.minusDays(3))) {
            // 闹钟早于提醒窗口（理论上不会发生），重新安排
            ReminderManager.scheduleFirstReminder(app, s);
            return;
        }
        if (s.getRemindCount() < 1) {
            s.setRemindCount(1);
            SubscriptionManager.getInstance(app).getDao().update(s);
        }
        ReminderManager.ensureNotificationChannel(app);
        ReminderManager.showFirstReminderNotification(app, s);
    }

    /**
     * 第二次提醒：只针对 pending_archive 订阅，且在到期当天（或之后）触发。
     */
    private void handleSecondReminder(Context app, Subscription s, SubscriptionManager manager) {
        if (!s.isPendingArchive()) {
            return;
        }
        LocalDate end = DateUtils.parseDate(s.getEndDate());
        if (end == null) {
            return;
        }
        LocalDate today = DateUtils.today();
        if (end.isBefore(today)) {
            // 到期日已过，直接归档
            manager.archiveNow(s);
            return;
        }
        if (today.isBefore(end)) {
            // 过早触发（例如用户提前改了到期日），重新安排
            ReminderManager.scheduleSecondReminder(app, s);
            return;
        }
        ReminderManager.ensureNotificationChannel(app);
        ReminderManager.showSecondReminderNotification(app, s);
    }

    /**
     * 到期次日自动归档任务：若用户对第二次提醒未作响应，到期后自动归档。
     */
    private void handleAutoArchive(Context app, Subscription s, SubscriptionManager manager) {
        if (!s.isPendingArchive()) {
            return;
        }
        LocalDate end = DateUtils.parseDate(s.getEndDate());
        LocalDate today = DateUtils.today();
        if (end != null && today.isBefore(end)) {
            // 尚未到期，重新安排
            ReminderManager.scheduleSecondReminder(app, s);
            return;
        }
        manager.archiveNow(s);
        broadcastDataChanged(app);
    }

    private void broadcastDataChanged(Context app) {
        Intent changed = new Intent(ReminderManager.ACTION_DATA_CHANGED);
        changed.setPackage(app.getPackageName());
        app.sendBroadcast(changed);
    }
}
