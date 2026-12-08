package com.sayyanaty.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** قاعدة بيانات العميل: جراجه وسجل الصيانة. الكتالوج مش هنا، الكتالوج ملف. */
class Db(context: Context) : SQLiteOpenHelper(context, "sayyanaty.db", null, 4) {

    override fun onConfigure(db: SQLiteDatabase) {
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE cars(id INTEGER PRIMARY KEY AUTOINCREMENT, catalog_car_id TEXT NOT NULL, " +
                "label TEXT, brand_ar TEXT, model_ar TEXT, year INTEGER NOT NULL DEFAULT 0, " +
                "engine_cc INTEGER NOT NULL DEFAULT 0, odometer INTEGER NOT NULL DEFAULT 0, " +
                "odometer_at INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL(
            "CREATE TABLE services(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "car_id INTEGER NOT NULL REFERENCES cars(id) ON DELETE CASCADE, part_id TEXT NOT NULL, " +
                "date TEXT, odometer INTEGER NOT NULL DEFAULT 0, cost_piastres INTEGER NOT NULL DEFAULT 0, " +
                "notes TEXT, created_at INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL(
            "CREATE TABLE custom_parts(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "car_id INTEGER NOT NULL REFERENCES cars(id) ON DELETE CASCADE, name TEXT NOT NULL, " +
                "interval_km INTEGER, interval_months INTEGER, created_at INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL("CREATE INDEX idx_custom_parts_car ON custom_parts(car_id)")
        db.execSQL("CREATE TABLE hidden_parts(car_id INTEGER NOT NULL REFERENCES cars(id) ON DELETE CASCADE, part_id TEXT NOT NULL, PRIMARY KEY(car_id, part_id))")
        db.execSQL("CREATE TABLE part_names(car_id INTEGER NOT NULL REFERENCES cars(id) ON DELETE CASCADE, part_id TEXT NOT NULL, name_ar TEXT NOT NULL, PRIMARY KEY(car_id, part_id))")
        db.execSQL("CREATE TABLE part_intervals(car_id INTEGER NOT NULL REFERENCES cars(id) ON DELETE CASCADE, part_id TEXT NOT NULL, interval_km INTEGER, interval_months INTEGER, PRIMARY KEY(car_id, part_id))")
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)")
        db.execSQL("CREATE INDEX idx_services_car ON services(car_id)")
        db.execSQL("CREATE INDEX idx_services_car_part ON services(car_id, part_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // ترحيلات تدريجية بس. ممنوع الحذف التدميري.
        if (oldVersion < 2) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS custom_parts(id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                    "car_id INTEGER NOT NULL REFERENCES cars(id) ON DELETE CASCADE, name TEXT NOT NULL, " +
                    "interval_km INTEGER, interval_months INTEGER, created_at INTEGER NOT NULL DEFAULT 0)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_custom_parts_car ON custom_parts(car_id)")
        }
        if (oldVersion < 4) {
            db.execSQL("CREATE TABLE IF NOT EXISTS part_intervals(car_id INTEGER NOT NULL REFERENCES cars(id) ON DELETE CASCADE, part_id TEXT NOT NULL, interval_km INTEGER, interval_months INTEGER, PRIMARY KEY(car_id, part_id))")
        }
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE IF NOT EXISTS hidden_parts(car_id INTEGER NOT NULL REFERENCES cars(id) ON DELETE CASCADE, part_id TEXT NOT NULL, PRIMARY KEY(car_id, part_id))")
            db.execSQL("CREATE TABLE IF NOT EXISTS part_names(car_id INTEGER NOT NULL REFERENCES cars(id) ON DELETE CASCADE, part_id TEXT NOT NULL, name_ar TEXT NOT NULL, PRIMARY KEY(car_id, part_id))")
        }
    }
}
