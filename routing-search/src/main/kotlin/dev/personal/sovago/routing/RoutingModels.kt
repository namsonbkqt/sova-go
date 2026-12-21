package dev.personal.sovago.routing

import dev.personal.sovago.coregeo.LatLon
import dev.personal.sovago.coregeo.VehicleProfile
import kotlinx.serialization.Serializable

@Serializable
data class PlaceResult(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double,
    val longitude: Double,
    val providerName: String,
)

@Serializable
data class RouteStep(
    val instruction: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val type: String = "straight",
    val bearingAfterDeg: Float? = null,
    val startLat: Double,
    val startLon: Double,
)

@Serializable
data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
)

@Serializable
data class RoutePlan(
    val id: String,
    val profileName: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val geometry: List<RoutePoint>,
    val steps: List<RouteStep>,
    val providerName: String,
    val createdAtMs: Long,
    val destinationLabel: String = "",
) {
    fun asLatLonList(): List<LatLon> = geometry.map { LatLon(it.latitude, it.longitude) }
}

sealed class RoutingError(val messageVi: String) {
    data object MissingApiKey : RoutingError(
        "Chưa nhập Geoapify API key. Vào Cài đặt để dán key miễn phí (hoặc dùng bản đồ & cảnh báo offline).",
    )
    data class HttpError(val code: Int) : RoutingError(
        when (code) {
            401, 403 -> "API key không hợp lệ hoặc bị từ chối (HTTP $code)."
            429 -> "Đã chạm giới hạn quota tạm thời (HTTP 429). Dùng tuyến đang lưu hoặc thử lại sau."
            else -> "Lỗi máy chủ bản đồ (HTTP $code)."
        },
    )
    data class NetworkError(val detail: String) : RoutingError(
        "Không có kết nối mạng hoặc hết thời gian chờ.",
    )
    data object EmptyResult : RoutingError("Không tìm thấy tuyến đường phù hợp.")
}

sealed class RoutingResult<out T> {
    data class Success<T>(val data: T) : RoutingResult<T>()
    data class Failure(val error: RoutingError) : RoutingResult<Nothing>()
}

data class RouteProgress(
    val activeStepIndex: Int,
    val nextStep: RouteStep?,
    val distanceToNextStepMeters: Double,
    val remainingDistanceMeters: Double,
    val remainingDurationSeconds: Double,
    val distanceFromRouteMeters: Double,
    val offRoute: Boolean,
    val arrived: Boolean,
    val shouldRequestReroute: Boolean,
)

interface RoutingProvider {
    suspend fun computeRoute(
        origin: LatLon,
        destination: LatLon,
        destinationLabel: String,
        profile: VehicleProfile,
    ): RoutingResult<RoutePlan>
}

interface GeocodingProvider {
    suspend fun search(
        query: String,
        near: LatLon?,
        limit: Int = 8,
    ): RoutingResult<List<PlaceResult>>
}
