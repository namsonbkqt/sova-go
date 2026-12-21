package dev.personal.sovago.alertsdb

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.personal.sovago.coregeo.GeoMath

@Entity(
    tableName = "alert_points",
    indices = [
        Index(value = ["gridKey"]),
        Index(value = ["source"]),
        Index(value = ["deleted"]),
    ],
)
data class AlertPointEntity(
    @PrimaryKey val id: String,
    val gridKey: String,
    val lat: Double,
    val lon: Double,
    val bearingDeg: Float?,
    val type: String,
    val speedLimitCarKmh: Int?,
    val speedLimitMotoKmh: Int?,
    val source: String,
    val verified: Boolean,
    val note: String?,
    val updatedAtMs: Long,
    val deleted: Boolean,
)

fun AlertPoint.toEntity(): AlertPointEntity = AlertPointEntity(
    id = id,
    gridKey = GeoMath.gridCellKey(latitude, longitude),
    lat = latitude,
    lon = longitude,
    bearingDeg = bearingDeg?.let { GeoMath.normalizeBearingDeg(it) },
    type = type.name,
    speedLimitCarKmh = speedLimitCarKmh,
    speedLimitMotoKmh = speedLimitMotoKmh,
    source = source.name,
    verified = verified,
    note = note,
    updatedAtMs = updatedAtMs,
    deleted = deleted,
)

fun AlertPointEntity.toDomain(): AlertPoint = AlertPoint(
    id = id,
    latitude = lat,
    longitude = lon,
    bearingDeg = bearingDeg,
    type = runCatching { AlertType.valueOf(type) }.getOrDefault(AlertType.HAZARD_CUSTOM),
    speedLimitCarKmh = speedLimitCarKmh,
    speedLimitMotoKmh = speedLimitMotoKmh,
    source = runCatching { DataSource.valueOf(source) }.getOrDefault(DataSource.IMPORTED),
    verified = verified,
    note = note,
    updatedAtMs = updatedAtMs,
    deleted = deleted,
)
