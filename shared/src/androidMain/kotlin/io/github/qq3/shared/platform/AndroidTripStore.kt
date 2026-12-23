package io.github.qq3.shared.platform

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.qq3.shared.TripEntry
import io.github.qq3.shared.TripPageResult
import io.github.qq3.shared.TripRowCodec
import io.github.qq3.shared.TripSchema
import io.github.qq3.shared.TripStore
import io.github.qq3.shared.TripStoreStats

/**
 * Android 端行程本地库。
 *
 * 用系统内置的 `SQLiteOpenHelper`，不引第三方依赖。
 * 表结构与行映射来自共享的 [TripSchema] / [TripRowCodec]。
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
            // 先补齐表结构（CREATE IF NOT EXISTS），再按版本迁移，不要 DROP（会丢历史行程）。
            TripSchema.STATEMENTS.forEach { db.execSQL(it) }
            if (oldVersion < 2) {
                // v2：地名选择策略变了，旧缓存（最近 POI 名）可能是错的，清空后重新解析。
                db.delete("place", null, null)
            }
        }
    }

    private val lock = Any()

    override fun loadTrips(vin: String): List<TripEntry> = synchronized(lock) {
        runCatching {
            helper.readableDatabase.query(
                "trip", null, "vin = ?", arrayOf(vin),
                null, null, "start_time DESC",
            ).use { c -> readAll(c) }
        }.getOrDefault(emptyList())
    }

    /**
     * 分页读取：先把「这一页包含哪几天」定下来，再整天地取回。
     *
     * 两步走而不是一条 SQL 带 LIMIT，是因为要保证**同一天不被拆到两页**：
     * 一条 `LIMIT n` 的行程查询会在某天中间截断，同一天的两段行程就分属两页，
     * 列表按 day 分组时会冒出两个同名日期标题。
     *
     * 具体做法：
     * 1. `SELECT DISTINCT day ... ORDER BY day DESC LIMIT limit + 1`——
     *    多取的那一天只用于判断 hasMore，不参与本页内容。
     * 2. 对定下来的这些天整天地取（不加 LIMIT），一天内按 start_time 倒序。
     *
     * 两条 SQL 都走 `idx_trip_vin_day`（vin, day DESC），代价可接受。
     */
    override fun loadTripsPage(
        vin: String,
        beforeDay: String?,
        limit: Int,
    ): TripPageResult = synchronized(lock) {
        runCatching {
            val db = helper.readableDatabase
            val safeLimit = limit.coerceAtLeast(1)

            // 1) 定页：多取一天用于探测「还有没有更早的」
            val days = mutableListOf<String>()
            val dayWhere = if (beforeDay != null) "vin = ? AND day < ?" else "vin = ?"
            val dayArgs = if (beforeDay != null) arrayOf(vin, beforeDay) else arrayOf(vin)
            db.rawQuery(
                "SELECT DISTINCT day FROM trip WHERE $dayWhere " +
                    "ORDER BY day DESC LIMIT ${safeLimit + 1}",
                dayArgs,
            ).use { c -> while (c.moveToNext()) days += c.getString(0) }

            val hasMore = days.size > safeLimit
            val pageDays = if (hasMore) days.subList(0, safeLimit) else days
            if (pageDays.isEmpty()) return@synchronized TripPageResult(emptyList(), false)

            // 2) 取页：这些天的**全部**行程
            val placeholders = pageDays.joinToString(",") { "?" }
            val pageArgs = arrayOf(vin) + pageDays.toTypedArray()
            val projection = TripRowCodec.COLUMNS.toTypedArray()
            db.query(
                "trip", projection,
                "vin = ? AND day IN ($placeholders)", pageArgs,
                null, null, "day DESC, start_time DESC",
            ).use { c -> TripPageResult(readAll(c), hasMore) }
        }.getOrDefault(TripPageResult(emptyList(), false))
    }

    /** 把游标读空；列顺序由 [TripRowCodec.COLUMNS] 的投影保证。 */
    private fun readAll(c: android.database.Cursor): List<TripEntry> {
        val out = ArrayList<TripEntry>(c.count)
        while (c.moveToNext()) {
            TripRowCodec.decode { idx -> getColumnValue(c, idx) }?.let { out += it }
        }
        return out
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
