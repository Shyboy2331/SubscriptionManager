package com.example.subscriptionmanager.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.subscriptionmanager.model.Subscription;

import java.util.ArrayList;
import java.util.List;

/**
 * subscriptions 表的增删改查。
 */
public class SubscriptionDao {

    private final SubscriptionDatabaseHelper helper;

    public SubscriptionDao(Context context) {
        this.helper = new SubscriptionDatabaseHelper(context);
    }

    public long insert(Subscription s) {
        SQLiteDatabase db = helper.getWritableDatabase();
        long id = db.insert(SubscriptionDatabaseHelper.TABLE_SUBSCRIPTIONS, null, toValues(s));
        if (id > 0) {
            s.setId(id);
        }
        return id;
    }

    public boolean update(Subscription s) {
        SQLiteDatabase db = helper.getWritableDatabase();
        int rows = db.update(SubscriptionDatabaseHelper.TABLE_SUBSCRIPTIONS, toValues(s),
                SubscriptionDatabaseHelper.COL_ID + " = ?", new String[]{String.valueOf(s.getId())});
        return rows > 0;
    }

    public boolean delete(long id) {
        SQLiteDatabase db = helper.getWritableDatabase();
        int rows = db.delete(SubscriptionDatabaseHelper.TABLE_SUBSCRIPTIONS,
                SubscriptionDatabaseHelper.COL_ID + " = ?", new String[]{String.valueOf(id)});
        return rows > 0;
    }

    public Subscription getById(long id) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = db.query(SubscriptionDatabaseHelper.TABLE_SUBSCRIPTIONS, null,
                SubscriptionDatabaseHelper.COL_ID + " = ?", new String[]{String.valueOf(id)},
                null, null, null);
        try {
            if (c.moveToFirst()) {
                return fromCursor(c);
            }
            return null;
        } finally {
            c.close();
        }
    }

    public List<Subscription> getAll() {
        return query(null, null, SubscriptionDatabaseHelper.COL_ID + " DESC");
    }

    public List<Subscription> getByStatus(String status) {
        return query(SubscriptionDatabaseHelper.COL_STATUS + " = ?", new String[]{status},
                SubscriptionDatabaseHelper.COL_END_DATE + " ASC");
    }

    /**
     * 当前订阅：有效 + 待归档（待归档在正式归档前仍属于当前订阅）。
     */
    public List<Subscription> getCurrent() {
        return query(SubscriptionDatabaseHelper.COL_STATUS + " IN (?, ?)",
                new String[]{Subscription.STATUS_ACTIVE, Subscription.STATUS_PENDING_ARCHIVE},
                SubscriptionDatabaseHelper.COL_END_DATE + " ASC");
    }

    public List<Subscription> getArchived(String keyword, String category) {
        StringBuilder where = new StringBuilder(SubscriptionDatabaseHelper.COL_STATUS + " = ?");
        List<String> args = new ArrayList<>();
        args.add(Subscription.STATUS_ARCHIVED);
        if (keyword != null && !keyword.trim().isEmpty()) {
            where.append(" AND ").append(SubscriptionDatabaseHelper.COL_NAME).append(" LIKE ?");
            args.add("%" + keyword.trim() + "%");
        }
        if (category != null && !category.trim().isEmpty()) {
            where.append(" AND ").append(SubscriptionDatabaseHelper.COL_CATEGORY).append(" = ?");
            args.add(category.trim());
        }
        return query(where.toString(), args.toArray(new String[0]),
                SubscriptionDatabaseHelper.COL_END_DATE + " DESC, " + SubscriptionDatabaseHelper.COL_ID + " DESC");
    }

    public int countByStatus(String status) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + SubscriptionDatabaseHelper.TABLE_SUBSCRIPTIONS +
                " WHERE " + SubscriptionDatabaseHelper.COL_STATUS + " = ?", new String[]{status});
        try {
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
            return 0;
        } finally {
            c.close();
        }
    }

    public int countCurrent() {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = db.rawQuery("SELECT COUNT(*) FROM " + SubscriptionDatabaseHelper.TABLE_SUBSCRIPTIONS +
                " WHERE " + SubscriptionDatabaseHelper.COL_STATUS + " IN (?, ?)",
                new String[]{Subscription.STATUS_ACTIVE, Subscription.STATUS_PENDING_ARCHIVE});
        try {
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
            return 0;
        } finally {
            c.close();
        }
    }

    private List<Subscription> query(String where, String[] args, String orderBy) {
        SQLiteDatabase db = helper.getReadableDatabase();
        List<Subscription> list = new ArrayList<>();
        Cursor c = db.query(SubscriptionDatabaseHelper.TABLE_SUBSCRIPTIONS, null, where, args, null, null, orderBy);
        try {
            while (c.moveToNext()) {
                list.add(fromCursor(c));
            }
        } finally {
            c.close();
        }
        return list;
    }

    private ContentValues toValues(Subscription s) {
        ContentValues v = new ContentValues();
        v.put(SubscriptionDatabaseHelper.COL_NAME, s.getName());
        v.put(SubscriptionDatabaseHelper.COL_PLAN, s.getPlan());
        v.put(SubscriptionDatabaseHelper.COL_PRICE, s.getPrice());
        v.put(SubscriptionDatabaseHelper.COL_CURRENCY, s.getCurrency());
        v.put(SubscriptionDatabaseHelper.COL_CYCLE_TYPE, s.getCycleType());
        v.put(SubscriptionDatabaseHelper.COL_CYCLE_VALUE, s.getCycleValue());
        v.put(SubscriptionDatabaseHelper.COL_START_DATE, s.getStartDate());
        v.put(SubscriptionDatabaseHelper.COL_END_DATE, s.getEndDate());
        v.put(SubscriptionDatabaseHelper.COL_CATEGORY, s.getCategory());
        v.put(SubscriptionDatabaseHelper.COL_STATUS, s.getStatus());
        v.put(SubscriptionDatabaseHelper.COL_REMIND_COUNT, s.getRemindCount());
        v.put(SubscriptionDatabaseHelper.COL_ARCHIVE_DATE, s.getArchiveDate());
        v.put(SubscriptionDatabaseHelper.COL_ARCHIVED_AT, s.getArchivedAt());
        v.put(SubscriptionDatabaseHelper.COL_NOTE, s.getNote());
        return v;
    }

    private Subscription fromCursor(Cursor c) {
        Subscription s = new Subscription();
        s.setId(c.getLong(c.getColumnIndexOrThrow(SubscriptionDatabaseHelper.COL_ID)));
        s.setName(c.getString(c.getColumnIndexOrThrow(SubscriptionDatabaseHelper.COL_NAME)));
        s.setPlan(getStringOrEmpty(c, SubscriptionDatabaseHelper.COL_PLAN));
        s.setPrice(c.getDouble(c.getColumnIndexOrThrow(SubscriptionDatabaseHelper.COL_PRICE)));
        s.setCurrency(getStringOrEmpty(c, SubscriptionDatabaseHelper.COL_CURRENCY));
        s.setCycleType(getStringOrEmpty(c, SubscriptionDatabaseHelper.COL_CYCLE_TYPE));
        s.setCycleValue(c.getInt(c.getColumnIndexOrThrow(SubscriptionDatabaseHelper.COL_CYCLE_VALUE)));
        s.setStartDate(getStringOrEmpty(c, SubscriptionDatabaseHelper.COL_START_DATE));
        s.setEndDate(getStringOrEmpty(c, SubscriptionDatabaseHelper.COL_END_DATE));
        s.setCategory(getStringOrEmpty(c, SubscriptionDatabaseHelper.COL_CATEGORY));
        s.setStatus(getStringOrEmpty(c, SubscriptionDatabaseHelper.COL_STATUS));
        s.setRemindCount(c.getInt(c.getColumnIndexOrThrow(SubscriptionDatabaseHelper.COL_REMIND_COUNT)));
        s.setArchiveDate(getStringOrNull(c, SubscriptionDatabaseHelper.COL_ARCHIVE_DATE));
        s.setArchivedAt(getStringOrNull(c, SubscriptionDatabaseHelper.COL_ARCHIVED_AT));
        s.setNote(getStringOrEmpty(c, SubscriptionDatabaseHelper.COL_NOTE));
        return s;
    }

    private String getStringOrEmpty(Cursor c, String column) {
        int idx = c.getColumnIndexOrThrow(column);
        if (c.isNull(idx)) {
            return "";
        }
        return c.getString(idx);
    }

    private String getStringOrNull(Cursor c, String column) {
        int idx = c.getColumnIndexOrThrow(column);
        if (c.isNull(idx)) {
            return null;
        }
        return c.getString(idx);
    }

    public void close() {
        helper.close();
    }
}
