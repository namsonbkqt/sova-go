package dev.personal.sovago.alertsdb

import java.util.UUID

/** Định dạng CSV gọn: `lat,lon,bearing,type,car_limit,moto_limit,note`. */
object CsvCodec {
    private const val HEADER = "lat,lon,bearing,type,car_limit,moto_limit,note"
    private const val VN_MIN_LAT = 6.4
    private const val VN_MAX_LAT = 23.6
    private const val VN_MIN_LON = 102.0
    private const val VN_MAX_LON = 118.0

    fun encode(points: List<AlertPoint>, personalOnly: Boolean = false): String {
        val sb = StringBuilder()
        sb.appendLine(HEADER)
        val filtered = if (personalOnly) {
            points.filter { !it.deleted && it.source == DataSource.PERSONAL }
        } else {
            points.filter { !it.deleted }
        }
        for (p in filtered) {
            val safeNote = escapeCsv(p.note.orEmpty())
            sb.appendLine(
                listOf(
                    p.latitude.toString(),
                    p.longitude.toString(),
                    p.bearingDeg?.toString().orEmpty(),
                    p.type.name,
                    p.speedLimitCarKmh?.toString().orEmpty(),
                    p.speedLimitMotoKmh?.toString().orEmpty(),
                    safeNote,
                ).joinToString(","),
            )
        }
        return sb.toString()
    }

    fun decode(rawCsv: String, source: DataSource = DataSource.IMPORTED): DecodeReport {
        val lines = rawCsv.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        val points = ArrayList<AlertPoint>()
        var skipped = 0
        var outsideVn = 0
        val now = System.currentTimeMillis()

        for ((index, line) in lines.withIndex()) {
            if (index == 0 && line.lowercase().startsWith("lat,")) continue
            val cols = parseCsvLine(line)
            if (cols.size < 4) {
                skipped++
                continue
            }
            val lat = cols[0].toDoubleOrNull()
            val lon = cols[1].toDoubleOrNull()
            val type = runCatching { AlertType.valueOf(cols[3].trim().uppercase()) }.getOrNull()
            if (lat == null || lon == null || type == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                skipped++
                continue
            }
            if (lat !in VN_MIN_LAT..VN_MAX_LAT || lon !in VN_MIN_LON..VN_MAX_LON) {
                outsideVn++
            }
            val bearing = cols[2].trim().toFloatOrNull()
            val carLimit = cols.getOrNull(4)?.trim()?.toIntOrNull()?.takeIf { it in 10..140 }
            val motoLimit = cols.getOrNull(5)?.trim()?.toIntOrNull()?.takeIf { it in 10..140 }
            val note = cols.getOrNull(6)?.takeIf { it.isNotBlank() }

            points.add(
                AlertPoint(
                    id = UUID.randomUUID().toString(),
                    latitude = lat,
                    longitude = lon,
                    bearingDeg = bearing,
                    type = type,
                    speedLimitCarKmh = carLimit,
                    speedLimitMotoKmh = motoLimit,
                    source = source,
                    verified = source == DataSource.PERSONAL,
                    note = note,
                    updatedAtMs = now,
                ),
            )
        }
        return DecodeReport(points = points, skippedCount = skipped, outsideVietnamCount = outsideVn)
    }

    private fun escapeCsv(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n')
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    current.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString())
        return result
    }
}
