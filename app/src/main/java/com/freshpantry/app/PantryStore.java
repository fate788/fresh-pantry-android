package com.freshpantry.app;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class PantryStore {
    public static final String FRIDGE = "fridge";
    public static final String FREEZER = "freezer";
    public static final String PANTRY = "pantry";
    public static final int MAX_NAME_LENGTH = 50;
    public static final int MAX_QUANTITY_LENGTH = 36;

    private static final String REMINDERS = "reminders_enabled";
    private static final String LAST_NOTIFICATION_DAY = "last_notification_day";
    private static final String[] FOOD_COLUMNS = {"id", "name", "quantity", "zone", "expires_day"};
    private static final String[] SHOPPING_COLUMNS = {"id", "name", "checked"};
    private static PantryStore instance;
    private final Context context;
    private final Database database;
    private final SharedPreferences preferences;

    public static synchronized PantryStore get(Context context) {
        if (instance == null) instance = new PantryStore(context.getApplicationContext());
        return instance;
    }

    private PantryStore(Context context) {
        this.context = context;
        database = new Database(context);
        preferences = context.getSharedPreferences("pantry_settings", Context.MODE_PRIVATE);
    }

    public static final class Food {
        public final long id;
        public final String name;
        public final String quantity;
        public final String zone;
        public final LocalDate expiresOn;

        private Food(Cursor cursor) {
            id = cursor.getLong(0);
            name = cursor.getString(1);
            quantity = cursor.getString(2);
            zone = cursor.getString(3);
            expiresOn = LocalDate.ofEpochDay(cursor.getLong(4));
        }

        public long daysRemaining(LocalDate today) {
            return ChronoUnit.DAYS.between(today, expiresOn);
        }
    }

    public static final class ShoppingItem {
        public final long id;
        public final String name;
        public final boolean checked;

        private ShoppingItem(Cursor cursor) {
            id = cursor.getLong(0);
            name = cursor.getString(1);
            checked = cursor.getInt(2) == 1;
        }
    }

    public List<Food> foods() {
        return queryFoods(null, null);
    }

    List<Food> foodsDueBy(LocalDate day) {
        return queryFoods("expires_day <= ?", new String[]{Long.toString(day.toEpochDay())});
    }

    private List<Food> queryFoods(String selection, String[] arguments) {
        SQLiteDatabase db = database.getReadableDatabase();
        List<Food> result = new ArrayList<>();
        try (Cursor rows = db.query("foods", FOOD_COLUMNS, selection, arguments, null, null, "expires_day, id")) {
            while (rows.moveToNext()) result.add(new Food(rows));
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized long addFood(String name, String quantity, String zone, LocalDate expiresOn) {
        return database.getWritableDatabase().insertOrThrow("foods", null, foodValues(name, quantity, zone, expiresOn));
    }

    public synchronized boolean updateFood(long id, String name, String quantity, String zone, LocalDate expiresOn) {
        SQLiteDatabase db = database.getWritableDatabase();
        boolean updated = db.update("foods", foodValues(name, quantity, zone, expiresOn), "id = ?", byId(id)) == 1;
        if (updated) ReminderReceiver.clearNotification(context);
        return updated;
    }

    public synchronized boolean removeFood(long id) {
        boolean removed = database.getWritableDatabase().delete("foods", "id = ?", byId(id)) == 1;
        if (removed) ReminderReceiver.clearNotification(context);
        return removed;
    }

    public synchronized int addSampleFoods() {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            // The sample button is intended for an empty pantry, so repeated taps do not add duplicates.
            try (Cursor row = db.rawQuery("SELECT 1 FROM foods LIMIT 1", null)) {
                if (row.moveToFirst()) {
                    db.setTransactionSuccessful();
                    return 0;
                }
            }
            LocalDate today = LocalDate.now();
            db.insertOrThrow("foods", null, foodValues("原味酸奶", "2 杯", FRIDGE, today));
            db.insertOrThrow("foods", null, foodValues("菠菜", "1 把", FRIDGE, today.plusDays(2)));
            db.insertOrThrow("foods", null, foodValues("冷冻虾仁", "1 袋", FREEZER, today.plusDays(9)));
            db.insertOrThrow("foods", null, foodValues("燕麦片", "1 盒", PANTRY, today.plusDays(24)));
            db.setTransactionSuccessful();
            return 4;
        } finally {
            db.endTransaction();
        }
    }

    public List<ShoppingItem> shopping() {
        SQLiteDatabase db = database.getReadableDatabase();
        List<ShoppingItem> result = new ArrayList<>();
        try (Cursor rows = db.query("shopping", SHOPPING_COLUMNS, null, null, null, null, "checked, id")) {
            while (rows.moveToNext()) result.add(new ShoppingItem(rows));
        }
        return Collections.unmodifiableList(result);
    }

    public synchronized long addShopping(String name) {
        String label = text(name, "购物条目", MAX_NAME_LENGTH, true);
        String key = trimWhitespace(Normalizer.normalize(label, Normalizer.Form.NFKC)).toLowerCase(Locale.ROOT);
        ContentValues values = new ContentValues();
        values.put("name", label);
        values.put("normal_name", key);
        SQLiteDatabase db = database.getWritableDatabase();
        try (Cursor row = db.query("shopping", new String[]{"id", "checked"}, "normal_name = ?", new String[]{key}, null, null, null)) {
            if (row.moveToFirst()) {
                long id = row.getLong(0);
                if (row.getInt(1) == 1) setShoppingChecked(id, false);
                return id;
            }
        }
        return db.insertOrThrow("shopping", null, values);
    }

    public synchronized boolean setShoppingChecked(long id, boolean checked) {
        ContentValues values = new ContentValues();
        values.put("checked", checked ? 1 : 0);
        return database.getWritableDatabase().update("shopping", values, "id = ?", byId(id)) == 1;
    }

    public synchronized boolean removeShopping(long id) {
        return database.getWritableDatabase().delete("shopping", "id = ?", byId(id)) == 1;
    }

    public boolean remindersEnabled() {
        return preferences.getBoolean(REMINDERS, false);
    }

    public synchronized void setRemindersEnabled(boolean enabled) {
        preferences.edit().putBoolean(REMINDERS, enabled).apply();
        if (enabled) ReminderReceiver.schedule(context);
        else ReminderReceiver.cancel(context);
    }

    boolean notificationAlreadySent(LocalDate day) {
        return preferences.getLong(LAST_NOTIFICATION_DAY, Long.MIN_VALUE) == day.toEpochDay();
    }

    void markNotificationSent(LocalDate day) {
        preferences.edit().putLong(LAST_NOTIFICATION_DAY, day.toEpochDay()).apply();
    }

    private static String[] byId(long id) {
        return new String[]{Long.toString(id)};
    }

    private static ContentValues foodValues(String name, String quantity, String zone, LocalDate expiresOn) {
        if (!FRIDGE.equals(zone) && !FREEZER.equals(zone) && !PANTRY.equals(zone)) {
            throw new IllegalArgumentException("请选择一个储存位置。");
        }
        ContentValues values = new ContentValues();
        values.put("name", text(name, "食材名称", MAX_NAME_LENGTH, true));
        values.put("quantity", text(quantity, "数量", MAX_QUANTITY_LENGTH, false));
        values.put("zone", zone);
        values.put("expires_day", Objects.requireNonNull(expiresOn, "请选择到期日期。").toEpochDay());
        return values;
    }

    private static String text(String source, String field, int max, boolean required) {
        String cleaned = source == null ? "" : trimWhitespace(source);
        if (cleaned.isEmpty() && required) throw new IllegalArgumentException("请输入" + field + "。");
        if (cleaned.length() > max) throw new IllegalArgumentException(field + "最多 " + max + " 个字符。");
        return cleaned;
    }

    private static String trimWhitespace(String source) {
        int start = 0;
        int end = source.length();
        while (start < end && isSpace(source.charAt(start))) start++;
        while (end > start && isSpace(source.charAt(end - 1))) end--;
        return source.substring(start, end);
    }

    private static boolean isSpace(char value) {
        return Character.isWhitespace(value) || Character.isSpaceChar(value);
    }

    private static final class Database extends SQLiteOpenHelper {
        Database(Context context) {
            super(context, "pantry.db", null, 1);
        }

        @Override public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE foods (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, "
                    + "quantity TEXT NOT NULL, zone TEXT NOT NULL CHECK(zone IN ('fridge','freezer','pantry')), "
                    + "expires_day INTEGER NOT NULL)");
            db.execSQL("CREATE INDEX foods_by_expiry ON foods(expires_day, id)");
            db.execSQL("CREATE TABLE shopping (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, "
                    + "normal_name TEXT NOT NULL UNIQUE, checked INTEGER NOT NULL DEFAULT 0 CHECK(checked IN (0,1)))");
        }

        @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            throw new IllegalStateException("No migration from " + oldVersion + " to " + newVersion);
        }
    }
}
