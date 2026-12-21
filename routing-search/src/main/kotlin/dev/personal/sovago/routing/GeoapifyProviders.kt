package dev.personal.sovago.routing

import dev.personal.sovago.coregeo.LatLon
import dev.personal.sovago.coregeo.VehicleProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.TimeUnit

private val sharedJson = Json { ignoreUnknownKeys = true }

fun defaultRoutingHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .build()

/** Parser thuần Kotlin để unit test dễ dàng không cần network. */
object GeoapifyParsers {
    fun parseRoutingResponse(
        body: String,
        profile: VehicleProfile,
        destinationLabel: String,
        nowMs: Long = System.currentTimeMillis(),
    ): RoutePlan? {
        val root = runCatching { sharedJson.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val feature = root["features"]?.jsonArray?.firstOrNull() as? JsonObject ?: return null
        val geometryObj = feature["geometry"]?.jsonObject ?: return null
        val geomType = geometryObj["type"]?.jsonPrimitive?.contentOrNull
        val coords = geometryObj["coordinates"]?.jsonArray ?: return null

        val points = ArrayList<RoutePoint>()
        when (geomType) {
            "LineString" -> coords.forEach { appendCoord(it as? JsonArray, points) }
            "MultiLineString" -> coords.forEach { seg ->
                (seg as? JsonArray)?.forEach { appendCoord(it as? JsonArray, points) }
            }
            else -> return null
        }
        if (points.size < 2) return null

        val props = feature["properties"]?.jsonObject ?: return null
        val distanceM = props["distance"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val durationS = props["time"]?.jsonPrimitive?.doubleOrNull ?: 0.0
        val legs = props["legs"] as? JsonArray
        val steps = ArrayList<RouteStep>()

        legs?.forEach { legEl ->
            val legObj = legEl as? JsonObject ?: return@forEach
            val legSteps = legObj["steps"] as? JsonArray ?: return@forEach
            legSteps.forEach { stepEl ->
                val s = stepEl as? JsonObject ?: return@forEach
                val fromIndex = s["from_index"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                val anchor = points.getOrElse(fromIndex.coerceIn(0, points.lastIndex)) { points.first() }
                val instructionObj = s["instruction"] as? JsonObject
                val text = instructionObj?.get("text")?.jsonPrimitive?.contentOrNull
                    ?: "Tiếp tục di chuyển"
                val type = instructionObj?.get("type")?.jsonPrimitive?.contentOrNull ?: "straight"
                steps.add(
                    RouteStep(
                        instruction = text,
                        distanceMeters = s["distance"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                        durationSeconds = s["time"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                        type = type,
                        bearingAfterDeg = s["bearing_after"]?.jsonPrimitive?.floatOrNull,
                        startLat = anchor.latitude,
                        startLon = anchor.longitude,
                    ),
                )
            }
        }

        return RoutePlan(
            id = UUID.randomUUID().toString(),
            profileName = profile.name,
            distanceMeters = distanceM,
            durationSeconds = durationS,
            geometry = points,
            steps = steps,
            providerName = "Geoapify (Valhalla)",
            createdAtMs = nowMs,
            destinationLabel = destinationLabel,
        )
    }

    fun parseGeocodingResponse(body: String): List<PlaceResult> {
        val root = runCatching { sharedJson.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val features = root["features"] as? JsonArray ?: return emptyList()
        val results = ArrayList<PlaceResult>()
        for (el in features) {
            val f = el as? JsonObject ?: continue
            val props = f["properties"] as? JsonObject ?: continue
            val lat = props["lat"]?.jsonPrimitive?.doubleOrNull ?: continue
            val lon = props["lon"]?.jsonPrimitive?.doubleOrNull ?: continue
            val name = props["name"]?.jsonPrimitive?.contentOrNull
                ?: props["address_line1"]?.jsonPrimitive?.contentOrNull
                ?: props["formatted"]?.jsonPrimitive?.contentOrNull
                ?: continue
            val address = props["formatted"]?.jsonPrimitive?.contentOrNull
                ?: props["address_line2"]?.jsonPrimitive?.contentOrNull
                ?: ""
            val placeId = props["place_id"]?.jsonPrimitive?.contentOrNull ?: "$lat,$lon"
            results.add(
                PlaceResult(
                    id = placeId,
                    name = name,
                    address = address,
                    latitude = lat,
                    longitude = lon,
                    providerName = "Geoapify",
                ),
            )
        }
        return results
    }

    fun parsePhotonResponse(body: String): List<PlaceResult> {
        val root = runCatching { sharedJson.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val features = root["features"] as? JsonArray ?: return emptyList()
        val results = ArrayList<PlaceResult>()
        for (el in features) {
            val f = el as? JsonObject ?: continue
            val coords = f["geometry"]?.jsonObject?.get("coordinates")?.jsonArray ?: continue
            if (coords.size < 2) continue
            val lon = coords[0].jsonPrimitive.doubleOrNull ?: continue
            val lat = coords[1].jsonPrimitive.doubleOrNull ?: continue
            val props = f["properties"] as? JsonObject ?: continue
            val name = props["name"]?.jsonPrimitive?.contentOrNull
                ?: props["street"]?.jsonPrimitive?.contentOrNull
                ?: continue
            val addrParts = listOfNotNull(
                props["street"]?.jsonPrimitive?.contentOrNull,
                props["district"]?.jsonPrimitive?.contentOrNull,
                props["city"]?.jsonPrimitive?.contentOrNull,
                props["state"]?.jsonPrimitive?.contentOrNull,
            ).distinct()
            val osmId = props["osm_id"]?.jsonPrimitive?.contentOrNull ?: "$lat,$lon"
            results.add(
                PlaceResult(
                    id = "photon:$osmId",
                    name = name,
                    address = addrParts.joinToString(", "),
                    latitude = lat,
                    longitude = lon,
                    providerName = "Photon",
                ),
            )
        }
        return results
    }

    private fun appendCoord(arr: JsonArray?, out: MutableList<RoutePoint>) {
        if (arr == null || arr.size < 2) return
        val lon = arr[0].jsonPrimitive.doubleOrNull ?: return
        val lat = arr[1].jsonPrimitive.doubleOrNull ?: return
        out.add(RoutePoint(latitude = lat, longitude = lon))
    }
}

class GeoapifyRoutingProvider(
    private val apiKeyProvider: () -> String,
    private val client: OkHttpClient = defaultRoutingHttpClient(),
) : RoutingProvider {
    override suspend fun computeRoute(
        origin: LatLon,
        destination: LatLon,
        destinationLabel: String,
        profile: VehicleProfile,
    ): RoutingResult<RoutePlan> = withContext(Dispatchers.IO) {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isEmpty()) return@withContext RoutingResult.Failure(RoutingError.MissingApiKey)

        val url = "https://api.geoapify.com/v1/routing".toHttpUrlOrNull()!!.newBuilder()
            .addQueryParameter("waypoints", "${origin.latitude},${origin.longitude}|${destination.latitude},${destination.longitude}")
            .addQueryParameter("mode", profile.geoapifyMode)
            .addQueryParameter("lang", "vi")
            .addQueryParameter("apiKey", apiKey)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SovaGo-Android/1.0")
            .build()

        try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext RoutingResult.Failure(RoutingError.HttpError(resp.code))
                }
                val body = resp.body?.string().orEmpty()
                val plan = GeoapifyParsers.parseRoutingResponse(body, profile, destinationLabel)
                    ?: return@withContext RoutingResult.Failure(RoutingError.EmptyResult)
                RoutingResult.Success(plan)
            }
        } catch (t: Throwable) {
            RoutingResult.Failure(RoutingError.NetworkError(t.javaClass.simpleName))
        }
    }
}

class GeoapifyGeocodingProvider(
    private val apiKeyProvider: () -> String,
    private val photonBaseUrlProvider: () -> String = { "" },
    private val client: OkHttpClient = defaultRoutingHttpClient(),
) : GeocodingProvider {
    override suspend fun search(
        query: String,
        near: LatLon?,
        limit: Int,
    ): RoutingResult<List<PlaceResult>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext RoutingResult.Success(emptyList())

        val apiKey = apiKeyProvider().trim()
        if (apiKey.isNotEmpty()) {
            val builder = "https://api.geoapify.com/v1/geocode/search".toHttpUrlOrNull()!!.newBuilder()
                .addQueryParameter("text", trimmed)
                .addQueryParameter("lang", "vi")
                .addQueryParameter("filter", "countrycode:vn")
                .addQueryParameter("limit", limit.toString())
                .addQueryParameter("apiKey", apiKey)
            if (near != null) {
                builder.addQueryParameter("bias", "proximity:${near.longitude},${near.latitude}")
            }
            val req = Request.Builder()
                .url(builder.build())
                .header("User-Agent", "SovaGo-Android/1.0")
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext RoutingResult.Failure(RoutingError.HttpError(resp.code))
                    }
                    val list = GeoapifyParsers.parseGeocodingResponse(resp.body?.string().orEmpty())
                    return@withContext RoutingResult.Success(list)
                }
            } catch (t: Throwable) {
                // Nếu có cấu hình Photon tự host/fallback thì thử tiếp phía dưới
                val fallback = photonBaseUrlProvider().trim()
                if (fallback.isEmpty()) {
                    return@withContext RoutingResult.Failure(RoutingError.NetworkError(t.javaClass.simpleName))
                }
            }
        }

        val photonBase = photonBaseUrlProvider().trim()
        if (photonBase.isEmpty()) {
            return@withContext RoutingResult.Failure(RoutingError.MissingApiKey)
        }
        val baseUrl = photonBase.trimEnd('/').plus("/api").toHttpUrlOrNull()
            ?: return@withContext RoutingResult.Failure(RoutingError.NetworkError("URL Photon không hợp lệ"))
        val pBuilder = baseUrl.newBuilder()
            .addQueryParameter("q", trimmed)
            .addQueryParameter("limit", limit.toString())
        if (near != null) {
            pBuilder.addQueryParameter("lat", near.latitude.toString())
            pBuilder.addQueryParameter("lon", near.longitude.toString())
        }
        val pReq = Request.Builder()
            .url(pBuilder.build())
            .header("User-Agent", "SovaGo-Android/1.0")
            .build()
        try {
            client.newCall(pReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext RoutingResult.Failure(RoutingError.HttpError(resp.code))
                }
                val list = GeoapifyParsers.parsePhotonResponse(resp.body?.string().orEmpty())
                RoutingResult.Success(list)
            }
        } catch (t: Throwable) {
            RoutingResult.Failure(RoutingError.NetworkError(t.javaClass.simpleName))
        }
    }
}
