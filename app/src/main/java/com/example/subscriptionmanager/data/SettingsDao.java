package com.example.subscriptionmanager.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

/**
 * settings 表的读写。当前只有 monthly_budget 一项设置。
 */
public class SettingsDao {

    private final SubscriptionDatabaseHelper helper;

    public SettingsDao(Context context) {
        this.helper = new SubscriptionDatabaseHelper(context);
    }

    /**
     * 获取每月预算。返回 0 表示用户尚未设置预算。
     */
    public double getMonthlyBudget() {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor c = db.query(SubscriptionDatabaseHelper.TABLE_SETTINGS,
                new String[]{SubscriptionDatabaseHelper.COL_MONTHLY_BUDGET},
                SubscriptionDatabaseHelper.COL_ID + " = ?", new String[]{"1"},
                null, null, null);
        try {
            if (c.moveToFirst()) {
                return c.getDouble(0);
            }
            return 0;
        } finally {
            c.close();
        }
    }

    public void setMonthlyBudget(double budget) {
        SQLiteDatabase db = helper.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(SubscriptionDatabaseHelper.COL_ID, 1);
        v.put(SubscriptionDatabaseHelper.COL_MONTHLY_BUDGET, Math.max(0, budget));
        db.insertWithOnConflict(SubscriptionDatabaseHelper.TABLE_SETTINGS, null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void close() {
        helper.close();
    }
}
