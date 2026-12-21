package dev.personal.sovago.alertsdb

import dev.personal.sovago.coregeo.GeoMath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Kho quản lý điểm cảnh báo cục bộ.
 * - Truy vấn theo lưới không gian `gridKey` thay vì quét toàn bảng.
 * - Điểm `PERSONAL` luôn được ưu tiên hơn `OSM` trong bán kính 25m cùng loại & chiều.
 * - Tôn trọng soft-delete để lần re-import OSM sau không hồi sinh điểm đã xoá.
 */
class AlertRepository(
    private val dao: AlertDao,
) {
    fun observeAllActive(): Flow<List<AlertPoint>> =
        dao.observeAllActive().map { list -> list.map(AlertPointEntity::toDomain) }

    fun observeActiveCount(): Flow<Int> = dao.observeActiveCount()

    suspend fun getAllActive(): List<AlertPoint> = dao.getAllActive().map(AlertPointEntity::toDomain)

    suspend fun queryNearby(
        latitude: Double,
        longitude: Double,
        radiusMeters: Float = 1_200f,
    ): List<AlertPoint> {
        val keys = GeoMath.surroundingGridKeys(latitude, longitude, radiusMeters)
        val candidates = dao.queryByGridKeys(keys)
        return candidates
            .asSequence()
            .filter { entity ->
                GeoMath.haversineMeters(latitude, longitude, entity.lat, entity.lon) <= radiusMeters
            }
            .map(AlertPointEntity::toDomain)
            .toList()
    }

    suspend fun upsertPersonal(
        latitude: Double,
        longitude: Double,
        bearingDeg: Float?,
        type: AlertType,
        speedLimitCarKmh: Int?,
        speedLimitMotoKmh: Int?,
        note: String? = null,
        existingId: String? = null,
    ): AlertPoint {
        val point = AlertPoint(
            id = existingId ?: UUID.randomUUID().toString(),
            latitude = latitude,
            longitude = longitude,
            bearingDeg = bearingDeg?.let { GeoMath.normalizeBearingDeg(it) },
            type = type,
            speedLimitCarKmh = speedLimitCarKmh,
            speedLimitMotoKmh = speedLimitMotoKmh,
            source = DataSource.PERSONAL,
            verified = true,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            updatedAtMs = System.currentTimeMillis(),
            deleted = false,
        )
        dao.upsert(point.toEntity())
        return point
    }

    suspend fun deletePoint(id: String) {
        val existing = dao.getById(id) ?: return
        if (existing.source == DataSource.OSM.name) {
            dao.softDelete(id, System.currentTimeMillis())
        } else {
            dao.hardDeleteNonOsm(id)
        }
    }

    suspend fun importGeoJson(input: InputStream, fallbackSource: DataSource = DataSource.IMPORTED): ImportSummary {
        val text = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val report = GeoJsonCodec.decode(text, fallbackSource)
        return mergeImported(report)
    }

    suspend fun importCsv(input: InputStream, source: DataSource = DataSource.IMPORTED): ImportSummary {
        val text = input.bufferedReader(Charsets.UTF_8).use { it.readText() }
        val report = CsvCodec.decode(text, source)
        return mergeImported(report)
    }

    suspend fun exportGeoJson(output: OutputStream, personalOnly: Boolean = false) {
        val active = getAllActive()
        val text = GeoJsonCodec.encode(active, personalOnly)
        output.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
    }

    suspend fun exportCsv(output: OutputStream, personalOnly: Boolean = false) {
        val active = getAllActive()
        val text = CsvCodec.encode(active, personalOnly)
        output.bufferedWriter(Charsets.UTF_8).use { it.write(text) }
    }

    private suspend fun mergeImported(report: DecodeReport): ImportSummary {
        val existingAll = dao.getAllIncludingDeleted().associateBy { it.id }
        val personalByGrid = existingAll.values
            .filter { !it.deleted && it.source == DataSource.PERSONAL.name }
            .groupBy { it.gridKey }

        val toUpsert = ArrayList<AlertPointEntity>()
        var skippedOverridden = 0

        for (candidate in report.points) {
            val existing = existingAll[candidate.id]
            // Không hồi sinh điểm đã bị xoá hoặc ghi đè điểm PERSONAL bằng OSM
            if (existing != null && existing.deleted && candidate.source == DataSource.OSM) {
                skippedOverridden++
                continue
            }
            if (existing != null && existing.source == DataSource.PERSONAL.name && candidate.source == DataSource.OSM) {
                skippedOverridden++
                continue
            }
            if (candidate.source == DataSource.OSM) {
                val neighborKeys = GeoMath.surroundingGridKeys(candidate.latitude, candidate.longitude, 50f)
                val overriddenByNearbyPersonal = neighborKeys
                    .flatMap { personalByGrid[it].orEmpty() }
                    .any { personal ->
                        personal.type == candidate.type.name &&
                            GeoMath.haversineMeters(candidate.latitude, candidate.longitude, personal.lat, personal.lon) <= 25.0 &&
                            (
                                personal.bearingDeg == null || candidate.bearingDeg == null ||
                                    GeoMath.angleDiffDeg(personal.bearingDeg, candidate.bearingDeg) <= 45f
                                )
                    }
                if (overriddenByNearbyPersonal) {
                    skippedOverridden++
                    continue
                }
            }
            toUpsert.add(candidate.toEntity())
        }

        if (toUpsert.isNotEmpty()) {
            dao.upsertAll(toUpsert)
        }
        return ImportSummary(
            insertedOrUpdated = toUpsert.size,
            skippedOverridden = skippedOverridden,
            skippedInvalid = report.skippedCount,
            outsideVietnamCount = report.outsideVietnamCount,
        )
    }
}
