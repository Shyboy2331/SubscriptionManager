package com.example.subscriptionmanager.manager;

import android.content.Context;

import com.example.subscriptionmanager.data.SubscriptionDao;
import com.example.subscriptionmanager.model.Subscription;
import com.example.subscriptionmanager.util.DateUtils;
import com.example.subscriptionmanager.util.SubscriptionCalculator;

import java.time.LocalDate;
import java.util.List;

/**
 * 订阅生命周期管理：新增、编辑、删除、续费、待归档、恢复保留、自动归档与启动检查。
 *
 * 所有会改变状态的方法都带有幂等保护（例如校验 expectedEndDate），
 * 避免用户重复点击通知或闹钟重复投递导致周期被推进两次。
 */
public class SubscriptionManager {

    private static volatile SubscriptionManager instance;

    private final Context context;
    private final SubscriptionDao dao;

    private SubscriptionManager(Context context) {
        this.context = context.getApplicationContext();
        this.dao = new SubscriptionDao(this.context);
    }

    public static SubscriptionManager getInstance(Context context) {
        if (instance == null) {
            synchronized (SubscriptionManager.class) {
                if (instance == null) {
                    instance = new SubscriptionManager(context);
                }
            }
        }
        return instance;
    }

    public SubscriptionDao getDao() {
        return dao;
    }

    public Subscription getById(long id) {
        return dao.getById(id);
    }

    // ------------------------------------------------------------------
    // 添加 / 编辑 / 删除
    // ------------------------------------------------------------------

    /**
     * 新增订阅：根据开始日期与周期自动计算当前周期到期日期，并安排第一次提醒。
     *
     * @return 新记录 id，参数无效时返回 -1
     */
    public long addSubscription(Subscription s) {
        if (s == null) {
            return -1;
        }
        if (!normalizeInput(s)) {
            return -1;
        }
        s.setId(0);
        s.setStatus(Subscription.STATUS_ACTIVE);
        s.setRemindCount(0);
        s.setArchiveDate(null);
        s.setArchivedAt(null);

        LocalDate start = DateUtils.parseDate(s.getStartDate());
        LocalDate end = SubscriptionCalculator.calculateInitialEndDate(start, s.getCycleType(), s.getCycleValue());
        if (end == null) {
            return -1;
        }
        s.setEndDate(DateUtils.format(end));

        long id = dao.insert(s);
        if (id > 0) {
            ReminderManager.scheduleFirstReminder(context, s);
        }
        return id;
    }

    /**
     * 编辑订阅。仅当开始日期或周期发生变化时重算到期日；否则保留当前周期（可能已续费多期）。
     * 已归档记录不可编辑。
     */
    public boolean updateSubscription(Subscription s) {
        if (s == null) {
            return false;
        }
        Subscription old = dao.getById(s.getId());
        if (old == null || old.isArchived()) {
            return false;
        }
        if (!normalizeInput(s)) {
            return false;
        }

        // 保留原有状态相关字段
        s.setStatus(old.getStatus());
        s.setRemindCount(old.getRemindCount());
        s.setArchiveDate(old.getArchiveDate());
        s.setArchivedAt(old.getArchivedAt());
        s.setEndDate(old.getEndDate());

        boolean dateRuleChanged = !equal(old.getStartDate(), s.getStartDate())
                || !equal(old.getCycleType(), s.getCycleType())
                || old.getCycleValue() != s.getCycleValue();
        if (dateRuleChanged) {
            LocalDate start = DateUtils.parseDate(s.getStartDate());
            LocalDate end = SubscriptionCalculator.calculateInitialEndDate(start, s.getCycleType(), s.getCycleValue());
            if (end == null) {
                return false;
            }
            s.setEndDate(DateUtils.format(end));
            s.setRemindCount(0);
            if (s.isPendingArchive()) {
                s.setArchiveDate(s.getEndDate());
            }
        }

        boolean updated = dao.update(s);
        if (!updated) {
            return false;
        }
        ReminderManager.cancelAll(context, s.getId());
        if (Subscription.STATUS_ACTIVE.equals(s.getStatus())) {
            ReminderManager.scheduleFirstReminder(context, s);
        } else if (s.isPendingArchive()) {
            ReminderManager.scheduleSecondReminder(context, s);
        }
        return true;
    }

    /** 删除记录（与归档区分：删除会物理移除数据，需用户二次确认）。 */
    public boolean deleteSubscription(long id) {
        ReminderManager.cancelAll(context, id);
        return dao.delete(id);
    }

    private boolean normalizeInput(Subscription s) {
        if (s.getStartDate() == null || DateUtils.parseDate(s.getStartDate()) == null) {
            return false;
        }
        if (s.getPrice() < 0 || Double.isNaN(s.getPrice()) || Double.isInfinite(s.getPrice())) {
            return false;
        }
        String currency = s.getCurrency();
        if (currency == null || currency.trim().isEmpty() || !com.example.subscriptionmanager.util.CurrencyManager.isSupported(currency)) {
            s.setCurrency(com.example.subscriptionmanager.util.CurrencyManager.BASE_CURRENCY);
        } else {
            s.setCurrency(currency.trim().toUpperCase(java.util.Locale.ROOT));
        }
        if (s.getCycleType() == null) {
            s.setCycleType(Subscription.CYCLE_MONTHLY);
        }
        if (Subscription.CYCLE_CUSTOM.equals(s.getCycleType())) {
            if (s.getCycleValue() <= 0) {
                return false;
            }
        } else {
            // 非自定义周期的 cycle_value 统一存 0
            s.setCycleValue(0);
        }
        if (s.getCategory() == null || s.getCategory().trim().isEmpty()) {
            s.setCategory("其他");
        }
        if (s.getName() == null) {
            s.setName("");
        }
        if (s.getPlan() == null) {
            s.setPlan("");
        }
        if (s.getNote() == null) {
            s.setNote("");
        }
        return true;
    }

    private boolean equal(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    // ------------------------------------------------------------------
    // 续费 / 待归档 / 归档
    // ------------------------------------------------------------------

    /**
     * 第一次提醒点击“继续续费”：推进一个周期并保持有效状态，重新安排下一次提醒。
     *
     * @param expectedEndDate 通知生成时的到期日期，用于幂等校验；为 null 时跳过校验
     */
    public boolean renew(long id, String expectedEndDate) {
        return advanceToNextCycle(id, expectedEndDate, false);
    }

    /**
     * 第二次提醒点击“继续保留”：撤销待归档并推进一个周期，恢复为有效订阅。
     */
    public boolean keepSubscription(long id, String expectedEndDate) {
        return advanceToNextCycle(id, expectedEndDate, true);
    }

    private boolean advanceToNextCycle(long id, String expectedEndDate, boolean requirePending) {
        Subscription s = dao.getById(id);
        if (s == null || s.isArchived()) {
            return false;
        }
        if (requirePending) {
            if (!s.isPendingArchive()) {
                return false;
            }
        } else if (!Subscription.STATUS_ACTIVE.equals(s.getStatus()) && !s.isPendingArchive()) {
            return false;
        }
        // 幂等保护：通知上的到期日与当前到期日不一致，说明已经处理过
        if (expectedEndDate != null && !expectedEndDate.isEmpty() && !expectedEndDate.equals(s.getEndDate())) {
            return false;
        }

        LocalDate anchorStart = DateUtils.parseDate(s.getStartDate());
        LocalDate oldEnd = DateUtils.parseDate(s.getEndDate());
        LocalDate today = DateUtils.today();
        if (oldEnd == null) {
            oldEnd = today;
        }

        // 必须推进至少一个周期
        LocalDate newEnd = SubscriptionCalculator.advanceCycle(oldEnd, anchorStart,
                s.getCycleType(), s.getCycleValue());
        if (newEnd == null) {
            newEnd = oldEnd;
        }
        // 若旧到期日早已过去（例如很久之后才点旧通知），继续推进到未来
        int guard = 0;
        while (!newEnd.isAfter(today) && guard < 1200) {
            LocalDate next = SubscriptionCalculator.advanceCycle(newEnd, anchorStart,
                    s.getCycleType(), s.getCycleValue());
            if (next == null || !next.isAfter(newEnd)) {
                break;
            }
            newEnd = next;
            guard++;
        }

        s.setEndDate(DateUtils.format(newEnd));
        s.setStatus(Subscription.STATUS_ACTIVE);
        s.setRemindCount(0);
        s.setArchiveDate(null);
        s.setArchivedAt(null);

        if (!dao.update(s)) {
            return false;
        }
        ReminderManager.cancelAll(context, id);
        ReminderManager.scheduleFirstReminder(context, s);
        return true;
    }

    /**
     * 第一次提醒点击“不再续费”：状态改为待归档，不删除记录，并安排到期当天的第二次提醒。
     */
    public boolean markPendingArchive(long id, String expectedEndDate) {
        Subscription s = dao.getById(id);
        if (s == null || !Subscription.STATUS_ACTIVE.equals(s.getStatus())) {
            return false;
        }
        if (expectedEndDate != null && !expectedEndDate.isEmpty() && !expectedEndDate.equals(s.getEndDate())) {
            return false;
        }
        s.setStatus(Subscription.STATUS_PENDING_ARCHIVE);
        s.setArchiveDate(s.getEndDate());
        if (s.getRemindCount() < 1) {
            s.setRemindCount(1);
        }
        if (!dao.update(s)) {
            return false;
        }
        ReminderManager.cancelAll(context, id);
        ReminderManager.scheduleSecondReminder(context, s);
        return true;
    }

    /**
     * 第二次提醒点击“确认结束”：立即将待归档订阅归档。
     */
    public boolean confirmArchive(long id) {
        Subscription s = dao.getById(id);
        if (s == null || !s.isPendingArchive()) {
            return false;
        }
        archiveNow(s);
        return true;
    }

    /**
     * 执行归档：仅修改状态并记录归档时间，不物理删除历史数据。
     */
    public void archiveNow(Subscription s) {
        if (s == null) {
            return;
        }
        s.setStatus(Subscription.STATUS_ARCHIVED);
        if (s.getArchiveDate() == null || s.getArchiveDate().isEmpty()) {
            s.setArchiveDate(s.getEndDate());
        }
        s.setArchivedAt(DateUtils.nowDateTime());
        dao.update(s);
        ReminderManager.cancelAll(context, s.getId());
    }

    // ------------------------------------------------------------------
    // 启动检查 / 自动归档
    // ------------------------------------------------------------------

    /**
     * 应用启动、设备重启后调用：
     * 1. 待归档且已过到期日的记录自动归档；
     * 2. 有效订阅若已错过到期日，按自动续费推进到未来周期；
     * 3. 重新安排所有未完成的提醒任务。
     *
     * @return 本次自动归档的记录数
     */
    public int performStartupCheck() {
        int archivedCount = 0;
        LocalDate today = DateUtils.today();

        // 1. 处理待归档记录
        List<Subscription> pendingList = dao.getByStatus(Subscription.STATUS_PENDING_ARCHIVE);
        for (Subscription s : pendingList) {
            LocalDate end = DateUtils.parseDate(s.getEndDate());
            if (end == null || end.isBefore(today)) {
                archiveNow(s);
                archivedCount++;
            } else {
                ReminderManager.scheduleSecondReminder(context, s);
            }
        }

        // 2. 处理有效订阅
        List<Subscription> activeList = dao.getByStatus(Subscription.STATUS_ACTIVE);
        for (Subscription s : activeList) {
            LocalDate end = DateUtils.parseDate(s.getEndDate());
            if (end == null) {
                continue;
            }
            if (end.isBefore(today)) {
                // 设备关机/错过通知导致周期已过：视为自动续费，推进到未来
                LocalDate start = DateUtils.parseDate(s.getStartDate());
                LocalDate newEnd = end;
                int guard = 0;
                while (newEnd.isBefore(today) && guard < 1200) {
                    LocalDate next = SubscriptionCalculator.advanceCycle(newEnd, start,
                            s.getCycleType(), s.getCycleValue());
                    if (next == null || !next.isAfter(newEnd)) {
                        break;
                    }
                    newEnd = next;
                    guard++;
                }
                if (!newEnd.isBefore(today)) {
                    s.setEndDate(DateUtils.format(newEnd));
                    s.setRemindCount(0);
                    dao.update(s);
                }
            }
            ReminderManager.scheduleFirstReminder(context, s);
        }
        return archivedCount;
    }
}
