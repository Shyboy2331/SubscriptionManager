package com.example.subscriptionmanager.model;

import java.util.Arrays;
import java.util.List;

/**
 * 订阅记录实体，对应 SQLite 中的 subscriptions 表。
 */
public class Subscription {

    public static final String STATUS_ACTIVE = "active";
    public static final String STATUS_PENDING_ARCHIVE = "pending_archive";
    public static final String STATUS_ARCHIVED = "archived";

    public static final String CYCLE_MONTHLY = "monthly";
    public static final String CYCLE_QUARTERLY = "quarterly";
    public static final String CYCLE_HALF_YEARLY = "halfyearly";
    public static final String CYCLE_YEARLY = "yearly";
    public static final String CYCLE_CUSTOM = "custom";

    public static final List<String> CATEGORIES = Arrays.asList(
            "视频娱乐", "音乐", "游戏", "办公效率", "云存储", "其他");

    private long id;
    private String name = "";
    private String plan = "";
    private double price;
    /** 订阅官方定价所用货币（ISO 4217，如 CNY/USD）；统计时按实时汇率换算为显示货币。 */
    private String currency = "CNY";
    private String cycleType = CYCLE_MONTHLY;
    /** 自定义周期天数；其它周期类型下无意义，固定为 0。 */
    private int cycleValue;
    private String startDate = "";
    private String endDate = "";
    private String category = "其他";
    private String status = STATUS_ACTIVE;
    private int remindCount;
    private String archiveDate;
    private String archivedAt;
    private String note = "";

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPlan() {
        return plan;
    }

    public void setPlan(String plan) {
        this.plan = plan;
    }

    public double getPrice() {
        return price;
    }

    public void setPrice(double price) {
        this.price = price;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getCycleType() {
        return cycleType;
    }

    public void setCycleType(String cycleType) {
        this.cycleType = cycleType;
    }

    public int getCycleValue() {
        return cycleValue;
    }

    public void setCycleValue(int cycleValue) {
        this.cycleValue = cycleValue;
    }

    public String getStartDate() {
        return startDate;
    }

    public void setStartDate(String startDate) {
        this.startDate = startDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public void setEndDate(String endDate) {
        this.endDate = endDate;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getRemindCount() {
        return remindCount;
    }

    public void setRemindCount(int remindCount) {
        this.remindCount = remindCount;
    }

    public String getArchiveDate() {
        return archiveDate;
    }

    public void setArchiveDate(String archiveDate) {
        this.archiveDate = archiveDate;
    }

    public String getArchivedAt() {
        return archivedAt;
    }

    public void setArchivedAt(String archivedAt) {
        this.archivedAt = archivedAt;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public boolean isArchived() {
        return STATUS_ARCHIVED.equals(status);
    }

    public boolean isPendingArchive() {
        return STATUS_PENDING_ARCHIVE.equals(status);
    }

    public Subscription copy() {
        Subscription other = new Subscription();
        other.id = id;
        other.name = name;
        other.plan = plan;
        other.price = price;
        other.currency = currency;
        other.cycleType = cycleType;
        other.cycleValue = cycleValue;
        other.startDate = startDate;
        other.endDate = endDate;
        other.category = category;
        other.status = status;
        other.remindCount = remindCount;
        other.archiveDate = archiveDate;
        other.archivedAt = archivedAt;
        other.note = note;
        return other;
    }
}
