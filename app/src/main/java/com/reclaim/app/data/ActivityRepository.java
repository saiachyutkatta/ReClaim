package com.reclaim.app.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.reclaim.app.model.ActivityEntry;

import java.util.ArrayList;
import java.util.List;

public class ActivityRepository {
    private final ActivityDbHelper helper;

    public ActivityRepository(Context ctx) { helper = new ActivityDbHelper(ctx.getApplicationContext()); }

    public void log(String userId, String type, String title, String desc, String entityId) {
        SQLiteDatabase db = helper.getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("user_id", userId);
        v.put("type", type);
        v.put("title", title);
        v.put("description", desc);
        v.put("entity_id", entityId);
        v.put("ts", System.currentTimeMillis());
        db.insert("activity", null, v);
    }

    public List<ActivityEntry> forUser(String userId, String typeFilter) {
        List<ActivityEntry> out = new ArrayList<>();
        SQLiteDatabase db = helper.getReadableDatabase();
        String where = "user_id=?";
        List<String> args = new ArrayList<>();
        args.add(userId);
        if (typeFilter != null && !typeFilter.equals("All")) {
            where += " AND type=?";
            args.add(typeFilter);
        }
        Cursor c = db.query("activity", null, where, args.toArray(new String[0]), null, null, "ts DESC");
        while (c.moveToNext()) {
            ActivityEntry e = new ActivityEntry();
            e.id = c.getLong(c.getColumnIndexOrThrow("id"));
            e.userId = c.getString(c.getColumnIndexOrThrow("user_id"));
            e.type = c.getString(c.getColumnIndexOrThrow("type"));
            e.title = c.getString(c.getColumnIndexOrThrow("title"));
            e.description = c.getString(c.getColumnIndexOrThrow("description"));
            e.entityId = c.getString(c.getColumnIndexOrThrow("entity_id"));
            e.timestamp = c.getLong(c.getColumnIndexOrThrow("ts"));
            out.add(e);
        }
        c.close();
        return out;
    }
}
