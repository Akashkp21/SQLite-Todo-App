package com.example.todo_app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.provider.BaseColumns

object TaskContract {
    object TaskEntry : BaseColumns {
        const val TABLE_NAME = "tasks"
        const val COLUMN_NAME_TASK_ID = "task_id"
        const val COLUMN_NAME_TASK_NAME = "task_name"
        const val COLUMN_NAME_ADDED_DATE = "task_added_date"
        const val COLUMN_NAME_DUE_DATE = "due_date"
    }
}

class DatabaseHelper(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        const val DATABASE_VERSION = 4
        const val DATABASE_NAME = "Tasks.db"

        private const val SQL_CREATE_ENTRIES =
            "CREATE TABLE ${TaskContract.TaskEntry.TABLE_NAME} (" +
                    "${TaskContract.TaskEntry.COLUMN_NAME_TASK_ID} INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "${TaskContract.TaskEntry.COLUMN_NAME_TASK_NAME} TEXT NOT NULL," +
                    "${TaskContract.TaskEntry.COLUMN_NAME_ADDED_DATE} TEXT NOT NULL," + // YYYY-MM-DD
                    "${TaskContract.TaskEntry.COLUMN_NAME_DUE_DATE} TEXT NOT NULL)"    // YYYY-MM-DD

        // Trigger: use date(...) so comparison is done as dates
        private const val SQL_CREATE_TRIGGER_INSERT =
            "CREATE TRIGGER validate_due_date_before_insert " +
                    "BEFORE INSERT ON ${TaskContract.TaskEntry.TABLE_NAME} " +
                    "FOR EACH ROW " +
                    "WHEN date(NEW.${TaskContract.TaskEntry.COLUMN_NAME_DUE_DATE}) < date(NEW.${TaskContract.TaskEntry.COLUMN_NAME_ADDED_DATE}) " +
                    "BEGIN " +
                    "    SELECT RAISE(ABORT, 'Error: Due date cannot be earlier than the added date.'); " +
                    "END;"

        // Validate on UPDATE too
        private const val SQL_CREATE_TRIGGER_UPDATE =
            "CREATE TRIGGER validate_due_date_before_update " +
                    "BEFORE UPDATE ON ${TaskContract.TaskEntry.TABLE_NAME} " +
                    "FOR EACH ROW " +
                    "WHEN date(NEW.${TaskContract.TaskEntry.COLUMN_NAME_DUE_DATE}) < date(NEW.${TaskContract.TaskEntry.COLUMN_NAME_ADDED_DATE}) " +
                    "BEGIN " +
                    "    SELECT RAISE(ABORT, 'Error: Due date cannot be earlier than the added date.'); " +
                    "END;"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(SQL_CREATE_ENTRIES)
        db.execSQL(SQL_CREATE_TRIGGER_INSERT)
        db.execSQL(SQL_CREATE_TRIGGER_UPDATE)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Development-time migration: drop and recreate.
        // For production, implement ALTER TABLE migrations or use Room.
        db.execSQL("DROP TABLE IF EXISTS ${TaskContract.TaskEntry.TABLE_NAME}")
        onCreate(db)
    }
}
