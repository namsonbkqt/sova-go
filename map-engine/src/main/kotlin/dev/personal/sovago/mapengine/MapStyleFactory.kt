package dev.personal.sovago.mapengine

import java.io.File

/**
 * Tạo MapLibre Style JSON chuẩn cho nguồn Protomaps PMTiles (offline `file://` hoặc stream `https://`).
 * Giữ gọn nhẹ, tự động chuyển màu Sáng/Tối và luôn kèm attribution OpenStreetMap.
 */
object MapStyleFactory {
    fun buildStyleJson(
        localPmTiles: File?,
        remotePmTilesUrl: String?,
        darkMode: Boolean,
    ): String {
        val sourceUrl = when {
            localPmTiles != null && localPmTiles.exists() -> "pmtiles://file://${localPmTiles.absolutePath}"
            !remotePmTilesUrl.isNullOrBlank() && remotePmTilesUrl.startsWith("https://") ->
                if (remotePmTilesUrl.startsWith("pmtiles://")) remotePmTilesUrl else "pmtiles://$remotePmTilesUrl"
            else -> null
        }

        val bg = if (darkMode) "#0E1117" else "#F2EFE9"
        val water = if (darkMode) "#152B42" else "#A9D3EC"
        val landuse = if (darkMode) "#16201A" else "#DCE8D2"
        val building = if (darkMode) "#1D2430" else "#DDD7CD"
        val minorRoad = if (darkMode) "#2A3240" else "#FFFFFF"
        val majorRoad = if (darkMode) "#3F4C63" else "#FBD27A"
        val highway = if (darkMode) "#D98A2B" else "#F59E0B"
        val labelColor = if (darkMode) "#E5EAF2" else "#202630"
        val labelHalo = if (darkMode) "#0E1117" else "#FFFFFF"

        if (sourceUrl == null) {
            // Fallback nền tối/sáng tối giản khi chưa tải PMTiles — vẫn vẽ tuyến & điểm cảnh báo offline
            return """
            {
              "version": 8,
              "name": "SOVA Go Fallback",
              "sources": {},
              "layers": [
                {"id": "background", "type": "background", "paint": {"background-color": "$bg"}}
              ]
            }
            """.trimIndent()
        }

        return """
        {
          "version": 8,
          "name": "${if (darkMode) "SOVA Go Dark" else "SOVA Go Light"}",
          "glyphs": "https://protomaps.github.io/basemaps-assets/fonts/{fontstack}/{range}.pbf",
          "sources": {
            "protomaps": {
              "type": "vector",
              "url": "$sourceUrl",
              "attribution": "© OpenStreetMap contributors"
            }
          },
          "layers": [
            {"id": "bg", "type": "background", "paint": {"background-color": "$bg"}},
            {"id": "earth", "type": "fill", "source": "protomaps", "source-layer": "earth", "paint": {"fill-color": "$bg"}},
            {"id": "landuse", "type": "fill", "source": "protomaps", "source-layer": "landuse", "paint": {"fill-color": "$landuse", "fill-opacity": 0.65}},
            {"id": "water", "type": "fill", "source": "protomaps", "source-layer": "water", "paint": {"fill-color": "$water"}},
            {"id": "buildings", "type": "fill", "source": "protomaps", "source-layer": "buildings", "minzoom": 13, "paint": {"fill-color": "$building"}},
            {
              "id": "roads_minor",
              "type": "line",
              "source": "protomaps",
              "source-layer": "roads",
              "filter": ["in", "pmap:kind", "minor_road", "other"],
              "layout": {"line-cap": "round", "line-join": "round"},
              "paint": {"line-color": "$minorRoad", "line-width": ["interpolate", ["linear"], ["zoom"], 10, 0.6, 14, 3.0, 17, 8.0]}
            },
            {
              "id": "roads_major",
              "type": "line",
              "source": "protomaps",
              "source-layer": "roads",
              "filter": ["in", "pmap:kind", "major_road", "medium_road"],
              "layout": {"line-cap": "round", "line-join": "round"},
              "paint": {"line-color": "$majorRoad", "line-width": ["interpolate", ["linear"], ["zoom"], 8, 1.0, 14, 4.5, 17, 11.0]}
            },
            {
              "id": "roads_highway",
              "type": "line",
              "source": "protomaps",
              "source-layer": "roads",
              "filter": ["==", "pmap:kind", "highway"],
              "layout": {"line-cap": "round", "line-join": "round"},
              "paint": {"line-color": "$highway", "line-width": ["interpolate", ["linear"], ["zoom"], 6, 1.2, 14, 6.0, 17, 13.0]}
            },
            {
              "id": "road_labels",
              "type": "symbol",
              "source": "protomaps",
              "source-layer": "roads",
              "minzoom": 12,
              "layout": {
                "symbol-placement": "line",
                "text-field": ["coalesce", ["get", "name:vi"], ["get", "name"]],
                "text-font": ["Noto Sans Regular"],
                "text-size": 11
              },
              "paint": {"text-color": "$labelColor", "text-halo-color": "$labelHalo", "text-halo-width": 1.2}
            },
            {
              "id": "place_labels",
              "type": "symbol",
              "source": "protomaps",
              "source-layer": "places",
              "layout": {
                "text-field": ["coalesce", ["get", "name:vi"], ["get", "name"]],
                "text-font": ["Noto Sans Medium"],
                "text-size": ["interpolate", ["linear"], ["zoom"], 5, 10, 12, 14]
              },
              "paint": {"text-color": "$labelColor", "text-halo-color": "$labelHalo", "text-halo-width": 1.5}
            }
          ]
        }
        """.trimIndent()
    }
}
