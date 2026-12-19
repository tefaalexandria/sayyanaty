package com.sayyanaty.app.data

import android.content.ContentValues
import android.content.Context

class Repo(context: Context) {
    private val helper = Db(context)
    private val db get() = helper.writableDatabase

    fun cars(): List<Car> {
        val out = ArrayList<Car>()
        db.rawQuery(
            "SELECT id, catalog_car_id, label, brand_ar, model_ar, year, engine_cc, odometer, odometer_at, created_at FROM cars ORDER BY id",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    Car(
                        id = c.getLong(0),
                        catalogCarId = c.getString(1) ?: "",
                        label = c.getString(2) ?: "",
                        brandAr = c.getString(3) ?: "",
                        modelAr = c.getString(4) ?: "",
                        year = c.getInt(5),
                        engineCc = c.getInt(6),
                        odometer = c.getInt(7),
                        odometerAt = c.getLong(8),
                        createdAt = c.getLong(9)
                    )
                )
            }
        }
        return out
    }

    fun addCar(car: Car): Long {
        val v = ContentValues()
        v.put("catalog_car_id", car.catalogCarId)
        v.put("label", car.label)
        v.put("brand_ar", car.brandAr)
        v.put("model_ar", car.modelAr)
        v.put("year", car.year)
        v.put("engine_cc", car.engineCc)
        v.put("odometer", car.odometer)
        v.put("odometer_at", car.odometerAt)
        v.put("created_at", car.createdAt)
        return db.insert("cars", null, v)
    }

    fun deleteCar(id: Long) {
        db.delete("cars", "id=?", arrayOf(id.toString()))
    }

    fun setOdometer(id: Long, km: Int) {
        val v = ContentValues()
        v.put("odometer", km)
        v.put("odometer_at", System.currentTimeMillis())
        db.update("cars", v, "id=?", arrayOf(id.toString()))
    }

    fun services(carId: Long): List<ServiceRecord> {
        val out = ArrayList<ServiceRecord>()
        db.rawQuery(
            "SELECT id, car_id, part_id, date, odometer, cost_piastres, notes, created_at FROM services WHERE car_id=? ORDER BY date DESC, id DESC",
            arrayOf(carId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    ServiceRecord(
                        id = c.getLong(0),
                        carId = c.getLong(1),
                        partId = c.getString(2) ?: "",
                        date = c.getString(3) ?: "",
                        odometer = c.getInt(4),
                        costPiastres = c.getLong(5),
                        notes = c.getString(6) ?: "",
                        createdAt = c.getLong(7)
                    )
                )
            }
        }
        return out
    }

    fun lastService(carId: Long, partId: String): ServiceRecord? {
        db.rawQuery(
            "SELECT id, car_id, part_id, date, odometer, cost_piastres, notes, created_at FROM services WHERE car_id=? AND part_id=? ORDER BY odometer DESC, date DESC, id DESC LIMIT 1",
            arrayOf(carId.toString(), partId)
        ).use { c ->
            if (!c.moveToFirst()) return null
            return ServiceRecord(
                id = c.getLong(0),
                carId = c.getLong(1),
                partId = c.getString(2) ?: "",
                date = c.getString(3) ?: "",
                odometer = c.getInt(4),
                costPiastres = c.getLong(5),
                notes = c.getString(6) ?: "",
                createdAt = c.getLong(7)
            )
        }
    }

    /** نفس نتيجة lastService لكل قطعة، بس باستعلام واحد بدل استعلام لكل قطعة. */
    fun lastServices(carId: Long): Map<String, ServiceRecord> {
        val rows = ArrayList<ServiceRecord>()
        db.rawQuery(
            "SELECT id, car_id, part_id, date, odometer, cost_piastres, notes, created_at FROM services " +
                "WHERE car_id=? ORDER BY odometer DESC, date DESC, id DESC",
            arrayOf(carId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                rows.add(
                    ServiceRecord(
                        id = c.getLong(0),
                        carId = c.getLong(1),
                        partId = c.getString(2) ?: "",
                        date = c.getString(3) ?: "",
                        odometer = c.getInt(4),
                        costPiastres = c.getLong(5),
                        notes = c.getString(6) ?: "",
                        createdAt = c.getLong(7)
                    )
                )
            }
        }
        return LastByPart.pick(rows)
    }

    fun addService(s: ServiceRecord): Long {
        val v = ContentValues()
        v.put("car_id", s.carId)
        v.put("part_id", s.partId)
        v.put("date", s.date)
        v.put("odometer", s.odometer)
        v.put("cost_piastres", s.costPiastres)
        v.put("notes", s.notes)
        v.put("created_at", s.createdAt)
        return db.insert("services", null, v)
    }

    fun deleteServices(carId: Long) {
        db.delete("services", "car_id=?", arrayOf(carId.toString()))
    }

    fun updateService(id: Long, date: String, odometer: Int, costPiastres: Long, notes: String): Boolean {
        val v = ContentValues()
        v.put("date", date)
        v.put("odometer", odometer)
        v.put("cost_piastres", costPiastres)
        v.put("notes", notes)
        return db.update("services", v, "id=?", arrayOf(id.toString())) > 0
    }

    fun deleteService(id: Long) {
        db.delete("services", "id=?", arrayOf(id.toString()))
    }

    fun customParts(carId: Long): List<CustomPart> {
        val out = ArrayList<CustomPart>()
        db.rawQuery(
            "SELECT id, car_id, name, interval_km, interval_months FROM custom_parts WHERE car_id=? ORDER BY id",
            arrayOf(carId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val km = c.getInt(3)
                val mo = c.getInt(4)
                out.add(
                    CustomPart(
                        id = c.getLong(0),
                        carId = c.getLong(1),
                        name = c.getString(2) ?: "",
                        intervalKm = if (km > 0) km else null,
                        intervalMonths = if (mo > 0) mo else null
                    )
                )
            }
        }
        return out
    }

    fun addCustomPart(carId: Long, name: String, intervalKm: Int?, intervalMonths: Int?): Long {
        val v = ContentValues()
        v.put("car_id", carId)
        v.put("name", name)
        if (intervalKm != null && intervalKm > 0) v.put("interval_km", intervalKm) else v.putNull("interval_km")
        if (intervalMonths != null && intervalMonths > 0) v.put("interval_months", intervalMonths) else v.putNull("interval_months")
        v.put("created_at", System.currentTimeMillis())
        return db.insert("custom_parts", null, v)
    }

    fun deleteCustomPart(id: Long) {
        db.delete("custom_parts", "id=?", arrayOf(id.toString()))
    }

    fun hiddenParts(carId: Long): Set<String> {
        val out = HashSet<String>()
        db.rawQuery("SELECT part_id FROM hidden_parts WHERE car_id=?", arrayOf(carId.toString())).use { c ->
            while (c.moveToNext()) out.add(c.getString(0))
        }
        return out
    }

    fun hidePart(carId: Long, partId: String) {
        val v = ContentValues()
        v.put("car_id", carId)
        v.put("part_id", partId)
        db.insertWithOnConflict("hidden_parts", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun showPart(carId: Long, partId: String) {
        db.delete("hidden_parts", "car_id=? AND part_id=?", arrayOf(carId.toString(), partId))
    }

    fun partNames(carId: Long): Map<String, String> {
        val out = HashMap<String, String>()
        db.rawQuery("SELECT part_id, name_ar FROM part_names WHERE car_id=?", arrayOf(carId.toString())).use { c ->
            while (c.moveToNext()) out[c.getString(0)] = c.getString(1)
        }
        return out
    }

    fun setPartName(carId: Long, partId: String, name: String) {
        val v = ContentValues()
        v.put("car_id", carId)
        v.put("part_id", partId)
        v.put("name_ar", name)
        db.insertWithOnConflict("part_names", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun partIntervals(carId: Long): Map<String, Pair<Int?, Int?>> {
        val out = HashMap<String, Pair<Int?, Int?>>()
        db.rawQuery("SELECT part_id, interval_km, interval_months FROM part_intervals WHERE car_id=?", arrayOf(carId.toString())).use { c ->
            while (c.moveToNext()) {
                val km = if (c.isNull(1)) null else c.getInt(1)
                val months = if (c.isNull(2)) null else c.getInt(2)
                out[c.getString(0)] = km to months
            }
        }
        return out
    }

    fun setPartInterval(carId: Long, partId: String, km: Int?, months: Int?) {
        val v = ContentValues()
        v.put("car_id", carId)
        v.put("part_id", partId)
        if (km == null) v.putNull("interval_km") else v.put("interval_km", km)
        if (months == null) v.putNull("interval_months") else v.put("interval_months", months)
        db.insertWithOnConflict("part_intervals", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun meta(key: String): String? {
        db.rawQuery("SELECT value FROM meta WHERE key=?", arrayOf(key)).use { c ->
            return if (c.moveToFirst()) c.getString(0) else null
        }
    }

    /** حدود «نبّهني قبل» من الإعدادات (14 يوم و500 كم لو مش متظبطة). */
    fun thresholds(): Thresholds = Thresholds(
        nearDays = meta(Due.KEY_NEAR_DAYS)?.toLongOrNull() ?: Due.DEFAULT_NEAR_DAYS,
        nearKm = meta(Due.KEY_NEAR_KM)?.toIntOrNull() ?: Due.DEFAULT_NEAR_KM
    )

    fun setThresholds(days: Int?, km: Int?) {
        if (days != null && days > 0) setMeta(Due.KEY_NEAR_DAYS, days.toString())
        if (km != null && km > 0) setMeta(Due.KEY_NEAR_KM, km.toString())
    }

    fun setMeta(key: String, value: String) {
        val v = ContentValues()
        v.put("key", key)
        v.put("value", value)
        db.insertWithOnConflict("meta", null, v, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }
}
