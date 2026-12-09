package io.github.qq3.shared.platform

import io.github.qq3.shared.TripEntry
import io.github.qq3.shared.TripRowCodec
import io.github.qq3.shared.TripSchema
import io.github.qq3.shared.TripStore
import io.github.qq3.shared.TripStoreStats
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Desktop 端行程本地库（sqlite-jdbc）。
 *
 * 表结构与行映射来自共享的 [TripSchema] / [TripRowCodec]，
 * 与 Android 实现保持完全一致。
 *
 * 库文件放在 `~/.chery-qq3/trips.db`，与会话文件同目录，便于用户自行清理。
 * 连接按需建立并复用：单连接 + `synchronized`，避免 SQLite 多写锁冲突。
 */
class DesktopTripStore(
    private val dbFile: File,
) : TripStore {

    private val lock = Any()
    private var connection: Connection? = null

    private fun conn(): Connection = synchronized(lock) {
        connection?.takeIf { !it.isClosed }?.let { return it }
        dbFile.parentFile?.mkdirs()
        val c = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
        c.createStatement().use { st ->
            // 并发写更稳；本应用写入量小，性能影响可忽略
            st.execute("PRAGMA journal_mode=WAL")
            TripSchema.STATEMENTS.forEach { st.execute(it) }
        }
        connection = c
        c
    }

    override fun loadTrips(vin: String): List<TripEntry> = synchronized(lock) {
        runCatching {
            conn().prepareStatement(
                "SELECT * FROM trip WHERE vin = ? ORDER BY start_time DESC"
            ).use { ps ->
                ps.setString(1, vin)
                ps.executeQuery().use { rs ->
                    val out = ArrayList<TripEntry>()
                    while (rs.next()) {
                        TripRowCodec.decode { idx -> rs.getObject(idx + 1) }?.let { out += it }
                    }
                    out
                }
            }
        }.getOrDefault(emptyList())
    }

    override fun saveTrips(vin: String, trips: List<TripEntry>) {
        synchronized(lock) {
            if (trips.isEmpty()) return@synchronized
            runCatching {
                val c = conn()
                val cols = TripRowCodec.COLUMNS.joinToString(", ")
                val placeholders = TripRowCodec.COLUMNS.joinToString(", ") { "?" }
                val sql = "INSERT OR REPLACE INTO trip ($cols) VALUES ($placeholders)"
                val now = System.currentTimeMillis()

                c.autoCommit = false
                try {
                    c.prepareStatement(sql).use { ps ->
                        for (trip in trips) {
                            val id = trip.id ?: continue
                            val row = TripRowCodec.encode(vin, trip.copy(id = id), now)
                            row.forEachIndexed { i, v -> ps.setObject(i + 1, v) }
                            ps.addBatch()
                        }
                        ps.executeBatch()
                    }
                    c.commit()
                } catch (e: Exception) {
                    runCatching { c.rollback() }
                    throw e
                } finally {
                    c.autoCommit = true
                }
            }
        }
    }

    override fun findPlaceName(geoKey: String): String? = synchronized(lock) {
        runCatching {
            conn().prepareStatement("SELECT name FROM place WHERE geo_key = ?").use { ps ->
                ps.setString(1, geoKey)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            }
        }.getOrNull()
    }

    override fun savePlaceName(geoKey: String, name: String) {
        synchronized(lock) {
            runCatching {
                conn().prepareStatement(
                    "INSERT OR REPLACE INTO place (geo_key, name, resolved_at) VALUES (?, ?, ?)"
                ).use { ps ->
                    ps.setString(1, geoKey)
                    ps.setString(2, name)
                    ps.setLong(3, System.currentTimeMillis())
                    ps.executeUpdate()
                }
            }
        }
    }

    override fun clearTrips(vin: String) {
        synchronized(lock) {
            runCatching {
                conn().prepareStatement("DELETE FROM trip WHERE vin = ?").use { ps ->
                    ps.setString(1, vin)
                    ps.executeUpdate()
                }
            }
        }
    }

    override fun clearAll() {
        synchronized(lock) {
            runCatching {
                val c = conn()
                c.createStatement().use { st ->
                    st.executeUpdate("DELETE FROM trip")
                    st.executeUpdate("DELETE FROM place")
                }
            }
        }
    }

    override fun stats(vin: String): TripStoreStats = synchronized(lock) {
        runCatching {
            val c = conn()
            val tripCount = c.prepareStatement("SELECT COUNT(*) FROM trip WHERE vin = ?").use { ps ->
                ps.setString(1, vin)
                ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
            }
            val placeCount = c.createStatement().use { st ->
                st.executeQuery("SELECT COUNT(*) FROM place").use { rs ->
                    if (rs.next()) rs.getInt(1) else 0
                }
            }
            val range = c.prepareStatement("SELECT MIN(day), MAX(day) FROM trip WHERE vin = ?").use { ps ->
                ps.setString(1, vin)
                ps.executeQuery().use { rs ->
                    if (rs.next()) rs.getString(1) to rs.getString(2) else null to null
                }
            }
            TripStoreStats(tripCount, placeCount, range.first, range.second)
        }.getOrDefault(TripStoreStats(0, 0, null, null))
    }

    /** 关闭连接（应用退出时调用）。 */
    fun close() = synchronized(lock) {
        runCatching { connection?.close() }
        connection = null
    }
}
