package dev.personal.sovago.mapengine

import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.personal.sovago.alertsdb.AlertPoint
import dev.personal.sovago.alertsdb.DataSource
import dev.personal.sovago.alertsdb.GeoJsonCodec
import dev.personal.sovago.coregeo.FilteredFix
import dev.personal.sovago.routing.RoutePlan
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import java.io.File

private const val SRC_ALERTS = "sova-alerts-src"
private const val SRC_ROUTE = "sova-route-src"
private const val SRC_USER = "sova-user-src"

@Composable
fun SovaMapView(
    fix: FilteredFix?,
    alertPoints: List<AlertPoint>,
    activeRoute: RoutePlan?,
    localPmTiles: File?,
    remotePmTilesUrl: String?,
    darkMode: Boolean,
    followVehicle: Boolean,
    tilt3d: Boolean,
    onUserPan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    remember(context) { MapLibre.getInstance(context) }

    val mapView = remember {
        MapView(context).apply { onCreate(null) }
    }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, mapView) {
        var destroyed = false
        val destroyOnce = {
            if (!destroyed) {
                destroyed = true
                mapView.onDestroy()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> destroyOnce()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            destroyOnce()
        }
    }

    val styleJson = remember(localPmTiles?.absolutePath, localPmTiles?.lastModified(), remotePmTilesUrl, darkMode) {
        MapStyleFactory.buildStyleJson(localPmTiles, remotePmTilesUrl, darkMode)
    }

    // Nạp / đổi style giữ nguyên tuyến đường & điểm cảnh báo
    LaunchedEffect(mapRef, styleJson) {
        val map = mapRef ?: return@LaunchedEffect
        styleReady = false
        map.setStyle(Style.Builder().fromJson(styleJson)) { style ->
            installDynamicLayers(style, darkMode)
            updateAlertsGeoJson(style, alertPoints)
            updateRouteGeoJson(style, activeRoute)
            updateUserGeoJson(style, fix)
            styleReady = true
        }
    }

    LaunchedEffect(styleReady, alertPoints) {
        if (!styleReady) return@LaunchedEffect
        mapRef?.getStyle { style -> updateAlertsGeoJson(style, alertPoints) }
    }

    LaunchedEffect(styleReady, activeRoute) {
        if (!styleReady) return@LaunchedEffect
        mapRef?.getStyle { style -> updateRouteGeoJson(style, activeRoute) }
    }

    LaunchedEffect(styleReady, fix, followVehicle, tilt3d) {
        val map = mapRef ?: return@LaunchedEffect
        if (styleReady) {
            map.getStyle { style -> updateUserGeoJson(style, fix) }
        }
        if (followVehicle && fix != null) {
            val bearing = fix.bearingDeg
            val pos = CameraPosition.Builder()
                .target(LatLng(fix.latitude, fix.longitude))
                .zoom(if (fix.speedKmh > 65f) 14.2 else 15.8)
                .tilt(if (tilt3d) 45.0 else 0.0)
                .bearing(if (tilt3d && bearing != null) bearing.toDouble() else 0.0)
                .build()
            map.animateCamera(CameraUpdateFactory.newCameraPosition(pos), 600)
        }
    }

    AndroidView(
        factory = {
            mapView.getMapAsync { map ->
                map.uiSettings.isAttributionEnabled = true
                map.uiSettings.isLogoEnabled = false
                map.uiSettings.isCompassEnabled = true
                // Mặc định mở vùng trung tâm Việt Nam nếu chưa có GPS
                map.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(16.0544, 108.2022))
                    .zoom(5.6)
                    .build()
                map.addOnCameraMoveStartedListener { reason ->
                    if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                        onUserPan()
                    }
                }
                mapRef = map
            }
            mapView
        },
        modifier = modifier,
    )
}

private fun installDynamicLayers(style: Style, darkMode: Boolean) {
    val clusterOpts = GeoJsonOptions()
        .withCluster(true)
        .withClusterMaxZoom(13)
        .withClusterRadius(45)

    if (style.getSource(SRC_ROUTE) == null) {
        style.addSource(GeoJsonSource(SRC_ROUTE))
    }
    if (style.getSource(SRC_ALERTS) == null) {
        style.addSource(GeoJsonSource(SRC_ALERTS, EMPTY_FEATURE_COLLECTION, clusterOpts))
    }
    if (style.getSource(SRC_USER) == null) {
        style.addSource(GeoJsonSource(SRC_USER))
    }

    if (style.getLayer("sova-route-casing") == null) {
        style.addLayer(
            LineLayer("sova-route-casing", SRC_ROUTE).withProperties(
                PropertyFactory.lineColor(if (darkMode) Color.parseColor("#0B3B66") else Color.parseColor("#1D4ED8")),
                PropertyFactory.lineWidth(10f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer("sova-route-line") == null) {
        style.addLayer(
            LineLayer("sova-route-line", SRC_ROUTE).withProperties(
                PropertyFactory.lineColor(Color.parseColor("#38BDF8")),
                PropertyFactory.lineWidth(6f),
                PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
            ),
        )
    }
    if (style.getLayer("sova-alerts-clusters") == null) {
        style.addLayer(
            CircleLayer("sova-alerts-clusters", SRC_ALERTS)
                .withFilter(Expression.has("point_count"))
                .withProperties(
                    PropertyFactory.circleColor(Color.parseColor("#EA580C")),
                    PropertyFactory.circleRadius(18f),
                    PropertyFactory.circleStrokeWidth(2f),
                    PropertyFactory.circleStrokeColor(Color.WHITE),
                ),
        )
    }
    if (style.getLayer("sova-alerts-cluster-count") == null) {
        style.addLayer(
            SymbolLayer("sova-alerts-cluster-count", SRC_ALERTS)
                .withFilter(Expression.has("point_count"))
                .withProperties(
                    PropertyFactory.textField(Expression.toString(Expression.get("point_count"))),
                    PropertyFactory.textSize(12f),
                    PropertyFactory.textColor(Color.WHITE),
                    PropertyFactory.textIgnorePlacement(true),
                    PropertyFactory.textAllowOverlap(true),
                ),
        )
    }
    if (style.getLayer("sova-alerts-points") == null) {
        style.addLayer(
            CircleLayer("sova-alerts-points", SRC_ALERTS)
                .withFilter(Expression.not(Expression.has("point_count")))
                .withProperties(
                    PropertyFactory.circleRadius(8f),
                    PropertyFactory.circleColor(
                        Expression.match(
                            Expression.get("source"),
                            Expression.color(Color.parseColor("#EF4444")),
                            Expression.stop(
                                DataSource.PERSONAL.name,
                                Expression.color(Color.parseColor("#22C55E")),
                            ),
                        ),
                    ),
                    PropertyFactory.circleStrokeWidth(2.5f),
                    PropertyFactory.circleStrokeColor(Color.WHITE),
                ),
        )
    }
    if (style.getLayer("sova-user-halo") == null) {
        style.addLayer(
            CircleLayer("sova-user-halo", SRC_USER).withProperties(
                PropertyFactory.circleRadius(18f),
                PropertyFactory.circleColor(Color.parseColor("#38BDF8")),
                PropertyFactory.circleOpacity(0.28f),
            ),
        )
    }
    if (style.getLayer("sova-user-dot") == null) {
        style.addLayer(
            CircleLayer("sova-user-dot", SRC_USER).withProperties(
                PropertyFactory.circleRadius(9f),
                PropertyFactory.circleColor(Color.parseColor("#0EA5E9")),
                PropertyFactory.circleStrokeWidth(3f),
                PropertyFactory.circleStrokeColor(Color.WHITE),
            ),
        )
    }
}

private fun updateAlertsGeoJson(style: Style, points: List<AlertPoint>) {
    val src = style.getSourceAs<GeoJsonSource>(SRC_ALERTS) ?: return
    val payload = GeoJsonCodec.encode(points)
    src.setGeoJson(payload)
}

private fun updateRouteGeoJson(style: Style, route: RoutePlan?) {
    val src = style.getSourceAs<GeoJsonSource>(SRC_ROUTE) ?: return
    if (route == null || route.geometry.size < 2) {
        src.setGeoJson(EMPTY_FEATURE_COLLECTION)
        return
    }
    val coords = route.geometry.joinToString(",") { "[${it.longitude},${it.latitude}]" }
    val geoJson = """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"LineString","coordinates":[$coords]},"properties":{}}]}"""
    src.setGeoJson(geoJson)
}

private fun updateUserGeoJson(style: Style, fix: FilteredFix?) {
    val src = style.getSourceAs<GeoJsonSource>(SRC_USER) ?: return
    if (fix == null) {
        src.setGeoJson(EMPTY_FEATURE_COLLECTION)
        return
    }
    val geoJson = """{"type":"FeatureCollection","features":[{"type":"Feature","geometry":{"type":"Point","coordinates":[${fix.longitude},${fix.latitude}]},"properties":{}}]}"""
    src.setGeoJson(geoJson)
}

private const val EMPTY_FEATURE_COLLECTION = """{"type":"FeatureCollection","features":[]}"""
