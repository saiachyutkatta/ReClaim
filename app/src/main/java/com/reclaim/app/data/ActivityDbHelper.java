package com.reclaim.app.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public class ActivityDbHelper extends SQLiteOpenHelper {
    private static final String DB = "activity.db";
    private static final int VER = 1;

    public ActivityDbHelper(Context ctx) { super(ctx, DB, null, VER); }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE activity (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id TEXT, type TEXT, title TEXT, description TEXT, entity_id TEXT, ts INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int o, int n) {
        db.execSQL("DROP TABLE IF EXISTS activity");
        onCreate(db);
    }
}
