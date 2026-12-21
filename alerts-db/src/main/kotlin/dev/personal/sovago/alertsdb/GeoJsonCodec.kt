package dev.personal.sovago.alertsdb

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.util.UUID

/** Mã hoá / giải mã GeoJSON FeatureCollection khớp với `tools/osm_to_alerts.py`. */
object GeoJsonCodec {
    private const val VN_MIN_LAT = 6.4
    private const val VN_MAX_LAT = 23.6
    private const val VN_MIN_LON = 102.0
    private const val VN_MAX_LON = 118.0

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    fun encode(points: List<AlertPoint>, personalOnly: Boolean = false): String {
        val selected = if (personalOnly) {
            points.filter { !it.deleted && it.source == DataSource.PERSONAL }
        } else {
            points.filter { !it.deleted }
        }

        val root = buildJsonObject {
            put("type", "FeatureCollection")
            put("metadata", buildJsonObject {
                put("attribution", "SOVA Go / © OpenStreetMap contributors (ODbL)")
                put("count", selected.size)
            })
            put("features", buildJsonArray {
                for (p in selected) {
                    add(
                        buildJsonObject {
                            put("type", "Feature")
                            put("geometry", buildJsonObject {
                                put("type", "Point")
                                put("coordinates", buildJsonArray {
                                    add(JsonPrimitive(p.longitude))
                                    add(JsonPrimitive(p.latitude))
                                })
                            })
                            put("properties", buildJsonObject {
                                put("id", p.id)
                                put("type", p.type.name)
                                put("bearingDeg", p.bearingDeg?.let(::JsonPrimitive) ?: JsonNull)
                                put("speedLimitCarKmh", p.speedLimitCarKmh?.let(::JsonPrimitive) ?: JsonNull)
                                put("speedLimitMotoKmh", p.speedLimitMotoKmh?.let(::JsonPrimitive) ?: JsonNull)
                                put("source", p.source.name)
                                put("verified", p.verified)
                                put("note", p.note?.let(::JsonPrimitive) ?: JsonNull)
                                put("updatedAtMs", p.updatedAtMs)
                            })
                        },
                    )
                }
            })
        }
        return json.encodeToString(JsonObject.serializer(), root)
    }

    fun decode(rawJson: String, fallbackSource: DataSource = DataSource.IMPORTED): DecodeReport {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return DecodeReport(emptyList(), skippedCount = 1, outsideVietnamCount = 0)
        val features = (root["features"] as? JsonArray)
            ?: return DecodeReport(emptyList(), skippedCount = 1, outsideVietnamCount = 0)

        val result = ArrayList<AlertPoint>(features.size)
        var skipped = 0
        var outsideVn = 0
        val now = System.currentTimeMillis()

        for (element in features) {
            val feature = element as? JsonObject
            if (feature == null) {
                skipped++
                continue
            }
            val geometry = feature["geometry"] as? JsonObject
            if (geometry == null) {
                skipped++
                continue
            }
            if (geometry["type"]?.jsonPrimitive?.contentOrNull != "Point") {
                skipped++
                continue
            }
            val coords = geometry["coordinates"]?.jsonArray
            if (coords == null || coords.size < 2) {
                skipped++
                continue
            }
            val lon = coords[0].jsonPrimitive.doubleOrNull
            val lat = coords[1].jsonPrimitive.doubleOrNull
            if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                skipped++
                continue
            }
            if (lat !in VN_MIN_LAT..VN_MAX_LAT || lon !in VN_MIN_LON..VN_MAX_LON) {
                outsideVn++
            }

            val props = feature["properties"] as? JsonObject
            val typeStr = props?.get("type")?.jsonPrimitive?.contentOrNull
            val type = typeStr?.let { runCatching { AlertType.valueOf(it) }.getOrNull() }
            if (props == null || type == null) {
                skipped++
                continue
            }

            val sourceStr = props["source"]?.jsonPrimitive?.contentOrNull
            val source = sourceStr?.let { runCatching { DataSource.valueOf(it) }.getOrNull() } ?: fallbackSource
            val id = props["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: UUID.randomUUID().toString()
            val bearing = (props["bearingDeg"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.floatOrNull
            val carLimit = (props["speedLimitCarKmh"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.intOrNull
            val motoLimit = (props["speedLimitMotoKmh"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.intOrNull
            val verified = (props["verified"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.booleanOrNull
                ?: (source == DataSource.PERSONAL)
            val note = (props["note"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull
            val updatedAt = (props["updatedAtMs"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.longOrNull ?: now

            result.add(
                AlertPoint(
                    id = id,
                    latitude = lat,
                    longitude = lon,
                    bearingDeg = bearing,
                    type = type,
                    speedLimitCarKmh = carLimit?.takeIf { it in 10..140 },
                    speedLimitMotoKmh = motoLimit?.takeIf { it in 10..140 },
                    source = source,
                    verified = verified,
                    note = note,
                    updatedAtMs = updatedAt,
                    deleted = false,
                ),
            )
        }
        return DecodeReport(points = result, skippedCount = skipped, outsideVietnamCount = outsideVn)
    }
}
