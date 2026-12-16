package com.example.subscriptionmanager.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * SQLite 数据库创建与升级。包含 subscriptions（订阅）与 settings（设置）两张表。
 */
public class SubscriptionDatabaseHelper extends SQLiteOpenHelper {

    public static final String DB_NAME = "subscription_manager.db";
    public static final int DB_VERSION = 2;

    public static final String TABLE_SUBSCRIPTIONS = "subscriptions";
    public static final String TABLE_SETTINGS = "settings";

    // subscriptions 字段
    public static final String COL_ID = "id";
    public static final String COL_NAME = "name";
    public static final String COL_PLAN = "plan";
    public static final String COL_PRICE = "price";
    public static final String COL_CURRENCY = "currency";
    public static final String COL_CYCLE_TYPE = "cycle_type";
    public static final String COL_CYCLE_VALUE = "cycle_value";
    public static final String COL_START_DATE = "start_date";
    public static final String COL_END_DATE = "end_date";
    public static final String COL_CATEGORY = "category";
    public static final String COL_STATUS = "status";
    public static final String COL_REMIND_COUNT = "remind_count";
    public static final String COL_ARCHIVE_DATE = "archive_date";
    public static final String COL_ARCHIVED_AT = "archived_at";
    public static final String COL_NOTE = "note";

    // settings 字段
    public static final String COL_MONTHLY_BUDGET = "monthly_budget";

    private static final String SQL_CREATE_SUBSCRIPTIONS =
            "CREATE TABLE " + TABLE_SUBSCRIPTIONS + " (" +
                    COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    COL_NAME + " TEXT NOT NULL, " +
                    COL_PLAN + " TEXT, " +
                    COL_PRICE + " REAL NOT NULL DEFAULT 0, " +
                    COL_CURRENCY + " TEXT NOT NULL DEFAULT 'CNY', " +
                    COL_CYCLE_TYPE + " TEXT NOT NULL DEFAULT 'monthly', " +
                    COL_CYCLE_VALUE + " INTEGER NOT NULL DEFAULT 0, " +
                    COL_START_DATE + " TEXT NOT NULL, " +
                    COL_END_DATE + " TEXT NOT NULL, " +
                    COL_CATEGORY + " TEXT, " +
                    COL_STATUS + " TEXT NOT NULL DEFAULT 'active', " +
                    COL_REMIND_COUNT + " INTEGER NOT NULL DEFAULT 0, " +
                    COL_ARCHIVE_DATE + " TEXT, " +
                    COL_ARCHIVED_AT + " TEXT, " +
                    COL_NOTE + " TEXT" +
                    ")";

    private static final String SQL_CREATE_SETTINGS =
            "CREATE TABLE " + TABLE_SETTINGS + " (" +
                    COL_ID + " INTEGER PRIMARY KEY, " +
                    COL_MONTHLY_BUDGET + " REAL NOT NULL DEFAULT 0" +
                    ")";

    public SubscriptionDatabaseHelper(Context context) {
        super(context.getApplicationContext(), DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(SQL_CREATE_SUBSCRIPTIONS);
        db.execSQL(SQL_CREATE_SETTINGS);
        // 预算默认值 0 表示用户尚未设置预算
        db.execSQL("INSERT OR IGNORE INTO " + TABLE_SETTINGS + " (" + COL_ID + ", " + COL_MONTHLY_BUDGET + ") VALUES (1, 0)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // v2：为订阅增加官方定价货币字段；历史记录均为人民币计价，默认 CNY
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE " + TABLE_SUBSCRIPTIONS + " ADD COLUMN " + COL_CURRENCY
                    + " TEXT NOT NULL DEFAULT 'CNY'");
        }
    }
}
