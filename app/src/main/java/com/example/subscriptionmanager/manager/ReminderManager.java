package com.example.subscriptionmanager.manager;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.subscriptionmanager.R;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.ui.SubscriptionDetailActivity;
import com.example.subscriptionmanager.util.CurrencyManager;
import com.example.subscriptionmanager.util.DateUtils;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;

/**
 * 通知与 AlarmManager 提醒的统一入口。
 *
 * 提醒采用两阶段机制：
 * - 第一次提醒：到期前 3 天 09:00（仅 active 订阅）
 * - 第二次提醒：到期当天 09:00（仅 pending_archive 订阅）
 * - 自动归档任务：到期次日 00:05（仅 pending_archive 订阅）
 *
 * 如果设备不允许精确闹钟，会自动退化为非精确闹钟，提醒可能延迟但不会丢失。
 */
public final class ReminderManager {

    public static final String ACTION_FIRST_REMINDER = "com.example.subscriptionmanager.action.FIRST_REMINDER";
    public static final String ACTION_SECOND_REMINDER = "com.example.subscriptionmanager.action.SECOND_REMINDER";
    public static final String ACTION_AUTO_ARCHIVE = "com.example.subscriptionmanager.action.AUTO_ARCHIVE";

    public static final String ACTION_RENEW = "com.example.subscriptionmanager.action.RENEW";
    public static final String ACTION_NO_RENEW = "com.example.subscriptionmanager.action.NO_RENEW";
    public static final String ACTION_CONFIRM_END = "com.example.subscriptionmanager.action.CONFIRM_END";
    public static final String ACTION_KEEP = "com.example.subscriptionmanager.action.KEEP";

    public static final String ACTION_DATA_CHANGED = "com.example.subscriptionmanager.action.DATA_CHANGED";

    public static final String EXTRA_SUB_ID = "extra_sub_id";
    public static final String EXTRA_EXPECTED_END = "extra_expected_end";

    public static final String CHANNEL_ID = "subscription_reminders";

    private static final int KIND_FIRST = 1;
    private static final int KIND_SECOND = 2;
    private static final int KIND_AUTO_ARCHIVE = 3;
    private static final int KIND_ACTION_RENEW = 4;
    private static final int KIND_ACTION_NO_RENEW = 5;
    private static final int KIND_ACTION_CONFIRM_END = 6;
    private static final int KIND_ACTION_KEEP = 7;
    private static final int KIND_CONTENT = 8;

    /** 延迟触发时使用的缓冲时间，避免闹钟时间已过导致立即触发不显示。 */
    private static final long IMMEDIATE_DELAY_MS = 5000L;

    private ReminderManager() {
    }

    public static void ensureNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "订阅到期提醒",
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("订阅到期前三天与到期当天的提醒");
        nm.createNotificationChannel(channel);
    }

    // ------------------------------------------------------------------
    // 闹钟安排
    // ------------------------------------------------------------------

    /** 安排第一次提醒：到期前三天 09:00。 */
    public static void scheduleFirstReminder(Context context, Subscription s) {
        if (s == null) {
            return;
        }
        cancelAlarm(context, ACTION_FIRST_REMINDER, requestCode(s.getId(), KIND_FIRST));
        if (!Subscription.STATUS_ACTIVE.equals(s.getStatus())) {
            return;
        }
        LocalDate end = DateUtils.parseDate(s.getEndDate());
        if (end == null) {
            return;
        }
        LocalDate today = DateUtils.today();
        if (end.isBefore(today)) {
            // 已逾期由 SubscriptionManager.performStartupCheck 处理
            return;
        }
        LocalDate remindDate = end.minusDays(3);
        long triggerAt = resolveTriggerTime(remindDate, 9, 0);
        PendingIntent pi = alarmIntent(context, ACTION_FIRST_REMINDER, s.getId(), s.getEndDate(),
                requestCode(s.getId(), KIND_FIRST));
        setAlarm(context, triggerAt, pi);
    }

    /** 安排第二次提醒（到期当天 09:00）以及到期次日自动归档任务。 */
    public static void scheduleSecondReminder(Context context, Subscription s) {
        if (s == null) {
            return;
        }
        cancelAlarm(context, ACTION_SECOND_REMINDER, requestCode(s.getId(), KIND_SECOND));
        cancelAlarm(context, ACTION_AUTO_ARCHIVE, requestCode(s.getId(), KIND_AUTO_ARCHIVE));
        if (!Subscription.STATUS_PENDING_ARCHIVE.equals(s.getStatus())) {
            return;
        }
        LocalDate end = DateUtils.parseDate(s.getEndDate());
        if (end == null) {
            return;
        }
        LocalDate today = DateUtils.today();
        if (end.isBefore(today)) {
            // 已过到期日：立即安排归档
            long trigger = System.currentTimeMillis() + IMMEDIATE_DELAY_MS;
            setAlarm(context, trigger, alarmIntent(context, ACTION_AUTO_ARCHIVE, s.getId(), s.getEndDate(),
                    requestCode(s.getId(), KIND_AUTO_ARCHIVE)));
            return;
        }
        long secondTrigger = resolveTriggerTime(end, 9, 0);
        setAlarm(context, secondTrigger, alarmIntent(context, ACTION_SECOND_REMINDER, s.getId(), s.getEndDate(),
                requestCode(s.getId(), KIND_SECOND)));

        LocalDate archiveDay = end.plusDays(1);
        long archiveTrigger = resolveTriggerTime(archiveDay, 0, 5);
        setAlarm(context, archiveTrigger, alarmIntent(context, ACTION_AUTO_ARCHIVE, s.getId(), s.getEndDate(),
                requestCode(s.getId(), KIND_AUTO_ARCHIVE)));
    }

    /** 取消某个订阅的全部闹钟与通知。 */
    public static void cancelAll(Context context, long subscriptionId) {
        cancelAlarm(context, ACTION_FIRST_REMINDER, requestCode(subscriptionId, KIND_FIRST));
        cancelAlarm(context, ACTION_SECOND_REMINDER, requestCode(subscriptionId, KIND_SECOND));
        cancelAlarm(context, ACTION_AUTO_ARCHIVE, requestCode(subscriptionId, KIND_AUTO_ARCHIVE));
        cancelNotification(context, subscriptionId);
    }

    /**
     * 计算触发时间：若目标日期时间已过，则在当前时间稍后触发（用于“已进入提醒窗口但尚未提醒”的情况）。
     */
    private static long resolveTriggerTime(LocalDate date, int hour, int minute) {
        ZoneId zone = ZoneId.systemDefault();
        ZonedDateTime target = date.atTime(hour, minute).atZone(zone);
        long trigger = target.toInstant().toEpochMilli();
        long now = System.currentTimeMillis();
        if (trigger <= now) {
            trigger = now + IMMEDIATE_DELAY_MS;
        }
        return trigger;
    }

    private static void setAlarm(Context context, long triggerAtMillis, PendingIntent pi) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        boolean exact = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            exact = am.canScheduleExactAlarms();
        }
        if (exact) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
        } else {
            // 无精确闹钟权限时退化：仍会触发，但系统可能延迟
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi);
        }
    }

    private static void cancelAlarm(Context context, String action, int requestCode) {
        AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(action);
        PendingIntent pi = PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pi != null) {
            am.cancel(pi);
            pi.cancel();
        }
    }

    private static PendingIntent alarmIntent(Context context, String action, long subId,
                                             String expectedEnd, int requestCode) {
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(action);
        intent.putExtra(EXTRA_SUB_ID, subId);
        intent.putExtra(EXTRA_EXPECTED_END, expectedEnd);
        return PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // ------------------------------------------------------------------
    // 通知展示
    // ------------------------------------------------------------------

    /** 第一次提醒通知：提供“继续续费 / 不再续费”两个操作。 */
    public static void showFirstReminderNotification(Context context, Subscription s) {
        if (!canPostNotifications(context)) {
            return;
        }
        ensureNotificationChannel(context);
        String title = "订阅即将到期：" + s.getName();
        CurrencyManager currency = CurrencyManager.getInstance(context);
        String priceText = currency.moneyFrom(s.getPrice(), s.getCurrency());
        String text = String.format(Locale.CHINA, "档位：%s ｜ 到期日：%s ｜ 预计扣费：%s",
                displayPlan(s.getPlan()), s.getEndDate(), priceText);

        PendingIntent contentIntent = contentIntent(context, s.getId());
        PendingIntent renewIntent = actionIntent(context, ACTION_RENEW, s.getId(), s.getEndDate(),
                requestCode(s.getId(), KIND_ACTION_RENEW));
        PendingIntent noRenewIntent = actionIntent(context, ACTION_NO_RENEW, s.getId(), s.getEndDate(),
                requestCode(s.getId(), KIND_ACTION_NO_RENEW));

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text + "\n请选择是否继续续费，若不续费请及时到对应平台关闭自动续费。"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .addAction(0, "继续续费", renewIntent)
                .addAction(0, "不再续费", noRenewIntent);

        notify(context, s.getId(), builder.build());
    }

    /** 第二次提醒通知（到期当天）：提供“确认结束 / 继续保留”两个操作。 */
    public static void showSecondReminderNotification(Context context, Subscription s) {
        if (!canPostNotifications(context)) {
            return;
        }
        ensureNotificationChannel(context);
        String title = "订阅今日到期：" + s.getName();
        CurrencyManager currency = CurrencyManager.getInstance(context);
        String priceText = currency.moneyFrom(s.getPrice(), s.getCurrency());
        String text = String.format(Locale.CHINA, "档位：%s ｜ 到期日：%s ｜ 金额：%s",
                displayPlan(s.getPlan()), s.getEndDate(), priceText);
        String big = text + "\n若不再续费，将在到期后自动归档；归档仅停止本应用的管理，请自行到对应平台取消自动续费。";

        PendingIntent contentIntent = contentIntent(context, s.getId());
        PendingIntent confirmIntent = actionIntent(context, ACTION_CONFIRM_END, s.getId(), s.getEndDate(),
                requestCode(s.getId(), KIND_ACTION_CONFIRM_END));
        PendingIntent keepIntent = actionIntent(context, ACTION_KEEP, s.getId(), s.getEndDate(),
                requestCode(s.getId(), KIND_ACTION_KEEP));

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(big))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(contentIntent)
                .addAction(0, "确认结束", confirmIntent)
                .addAction(0, "继续保留", keepIntent);

        notify(context, s.getId(), builder.build());
    }

    public static void cancelNotification(Context context, long subscriptionId) {
        NotificationManagerCompat.from(context).cancel(notificationId(subscriptionId));
    }

    private static void notify(Context context, long subscriptionId, android.app.Notification notification) {
        try {
            NotificationManagerCompat.from(context).notify(notificationId(subscriptionId), notification);
        } catch (SecurityException ignored) {
            // 通知权限被撤销时忽略
        }
    }

    private static boolean canPostNotifications(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(context, "android.permission.POST_NOTIFICATIONS")
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private static PendingIntent contentIntent(Context context, long subId) {
        Intent intent = new Intent(context, SubscriptionDetailActivity.class);
        intent.putExtra(SubscriptionDetailActivity.EXTRA_SUB_ID, subId);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(context, requestCode(subId, KIND_CONTENT), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent actionIntent(Context context, String action, long subId,
                                              String expectedEnd, int requestCode) {
        Intent intent = new Intent(context, ReminderActionReceiver.class).setAction(action);
        intent.putExtra(EXTRA_SUB_ID, subId);
        intent.putExtra(EXTRA_EXPECTED_END, expectedEnd);
        return PendingIntent.getBroadcast(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static int notificationId(long subId) {
        return (int) (subId % 1000000000L) + 1000;
    }

    private static int requestCode(long subId, int kind) {
        return (int) ((subId * 10 + kind) % Integer.MAX_VALUE);
    }

    private static String displayPlan(String plan) {
        return plan == null || plan.trim().isEmpty() ? "默认档位" : plan.trim();
    }
}
