package dev.personal.sovago.routing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class RouteCachePayload(
    val recentRoutes: List<RoutePlan> = emptyList(),
    val favoritePlaces: List<PlaceResult> = emptyList(),
)

/** Bộ nhớ cache cục bộ lưu tuyến đường gần đây & địa điểm yêu thích để dùng offline / tiết kiệm quota. */
class RouteCacheStore(
    private val cacheFile: File,
    private val maxRoutes: Int = 10,
) {
    private val json = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    suspend fun load(): RouteCachePayload = withContext(Dispatchers.IO) {
        if (!cacheFile.exists()) return@withContext RouteCachePayload()
        runCatching {
            json.decodeFromString(RouteCachePayload.serializer(), cacheFile.readText(Charsets.UTF_8))
        }.getOrDefault(RouteCachePayload())
    }

    suspend fun saveRoute(plan: RoutePlan) = withContext(Dispatchers.IO) {
        val current = load()
        val updated = (listOf(plan) + current.recentRoutes.filterNot { it.id == plan.id })
            .take(maxRoutes)
        write(current.copy(recentRoutes = updated))
    }

    suspend fun saveFavorite(place: PlaceResult) = withContext(Dispatchers.IO) {
        val current = load()
        val updated = (listOf(place) + current.favoritePlaces.filterNot { it.id == place.id })
            .take(20)
        write(current.copy(favoritePlaces = updated))
    }

    suspend fun removeFavorite(placeId: String) = withContext(Dispatchers.IO) {
        val current = load()
        write(current.copy(favoritePlaces = current.favoritePlaces.filterNot { it.id == placeId }))
    }

    private fun write(payload: RouteCachePayload) {
        cacheFile.parentFile?.mkdirs()
        val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
        tmp.writeText(json.encodeToString(RouteCachePayload.serializer(), payload), Charsets.UTF_8)
        tmp.renameTo(cacheFile)
    }
}
