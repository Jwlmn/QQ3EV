package io.github.qq3.shared.platform

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.qq3.shared.TripEntry
import io.github.qq3.shared.TripRowCodec
import io.github.qq3.shared.TripSchema
import io.github.qq3.shared.TripStore
import io.github.qq3.shared.TripStoreStats

/**
 * Android 端行程本地库。
 *
 * 用系统内置的 `SQLiteOpenHelper`，不引第三方依赖。
 * 表结构与行映射来自共享的 [TripSchema] / [TripRowCodec]，
 * 与 Desktop 实现保持完全一致。
 *
 * 所有方法都可能被 IO 线程并发调用，故统一 `synchronized`：
 * SQLite 本身支持并发，但这里的「先查再写」逻辑需要串行。
 */
class AndroidTripStore(context: Context) : TripStore {

    private val helper = object : SQLiteOpenHelper(
        context.applicationContext, DB_NAME, null, TripSchema.VERSION,
    ) {
        override fun onCreate(db: SQLiteDatabase) {
            TripSchema.STATEMENTS.forEach { db.execSQL(it) }
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            // v1 尚无升级路径。将来加列时在此按版本迁移，不要 DROP（会丢历史行程）。
            TripSchema.STATEMENTS.forEach { db.execSQL(it) }
        }
    }

    private val lock = Any()

    override fun loadTrips(vin: String): List<TripEntry> = synchronized(lock) {
        runCatching {
            helper.readableDatabase.query(
                "trip", null, "vin = ?", arrayOf(vin),
                null, null, "start_time DESC",
            ).use { c ->
                val out = ArrayList<TripEntry>(c.count)
                while (c.moveToNext()) {
                    // 列顺序与 TripRowCodec.COLUMNS 一致
                    TripRowCodec.decode { idx -> getColumnValue(c, idx) }?.let { out += it }
                }
                out
            }
        }.getOrDefault(emptyList())
    }

    override fun saveTrips(vin: String, trips: List<TripEntry>) {
        synchronized(lock) {
            if (trips.isEmpty()) return@synchronized
            runCatching {
                val db = helper.writableDatabase
                val now = System.currentTimeMillis()
                db.beginTransaction()
                try {
                    for (trip in trips) {
                        val id = trip.id ?: continue
                        val values = ContentValues()
                        val row = TripRowCodec.encode(vin, trip.copy(id = id), now)
                        TripRowCodec.COLUMNS.forEachIndexed { idx, col ->
                            val v = row[idx]
                            when (v) {
                                null -> values.putNull(col)
                                is String -> values.put(col, v)
                                is Double -> values.put(col, v)
                                is Long -> values.put(col, v)
                                is Int -> values.put(col, v)
                                else -> values.put(col, v.toString())
                            }
                        }
                        // 厂商数据可能修正里程/时长，用 REPLACE 覆盖旧值
                        db.replace("trip", null, values)
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
        }
        }
    }

    override fun findPlaceName(geoKey: String): String? = synchronized(lock) {
        runCatching {
            helper.readableDatabase.query(
                "place", arrayOf("name"), "geo_key = ?", arrayOf(geoKey),
                null, null, null,
            ).use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
    }

    override fun savePlaceName(geoKey: String, name: String) {
        synchronized(lock) {
            runCatching {
                val values = ContentValues().apply {
                    put("geo_key", geoKey)
                    put("name", name)
                    put("resolved_at", System.currentTimeMillis())
                }
                helper.writableDatabase.replace("place", null, values)
        }
        }
    }

    override fun clearTrips(vin: String) {
        synchronized(lock) {
            runCatching {
                helper.writableDatabase.delete("trip", "vin = ?", arrayOf(vin))
        }
        }
    }

    override fun clearAll() {
        synchronized(lock) {
            runCatching {
                val db = helper.writableDatabase
                db.delete("trip", null, null)
                db.delete("place", null, null)
        }
        }
    }

    override fun stats(vin: String): TripStoreStats = synchronized(lock) {
        runCatching {
            val db = helper.readableDatabase
            val tripCount = db.rawQuery(
                "SELECT COUNT(*) FROM trip WHERE vin = ?", arrayOf(vin),
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            val placeCount = db.rawQuery(
                "SELECT COUNT(*) FROM place", null,
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            val range = db.rawQuery(
                "SELECT MIN(day), MAX(day) FROM trip WHERE vin = ?", arrayOf(vin),
            ).use { if (it.moveToFirst()) it.getString(0) to it.getString(1) else null to null }
            TripStoreStats(tripCount, placeCount, range.first, range.second)
        }.getOrDefault(TripStoreStats(0, 0, null, null))
    }

    /** 按列序号取通用值，供 [TripRowCodec.decode] 使用。 */
    private fun getColumnValue(c: android.database.Cursor, index: Int): Any? {
        if (c.isNull(index)) return null
        return when (c.getType(index)) {
            android.database.Cursor.FIELD_TYPE_INTEGER -> c.getLong(index)
            android.database.Cursor.FIELD_TYPE_FLOAT -> c.getDouble(index)
            android.database.Cursor.FIELD_TYPE_STRING -> c.getString(index)
            else -> c.getString(index)
        }
    }

    private companion object {
        const val DB_NAME = "qq3_trips.db"
    }
}
