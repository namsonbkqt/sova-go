package dev.personal.sovago.mapengine

import java.io.File

sealed class MapStyleSource {
    data class FromJson(val json: String, val labelVi: String) : MapStyleSource()
    data class FromUri(val uri: String, val labelVi: String) : MapStyleSource()
}

/**
 * Nguồn style bản đồ chuẩn cho SOVA Go:
 * 1. Ưu tiên file `vietnam.pmtiles` cục bộ (Protomaps v4 schema dùng thuộc tính `kind`).
 * 2. Khi bật stream PMTiles từ URL Release (có hỗ trợ HTTP Range 206).
 * 3. Mặc định online dùng **OpenFreeMap** (miễn phí, không cần API key, đầy đủ đường/nhà/sông/tên tiếng Việt).
 */
object MapStyleFactory {
    const val OPENFREEMAP_DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"
    const val OPENFREEMAP_LIGHT_STYLE = "https://tiles.openfreemap.org/styles/liberty"

    fun resolveStyle(
        localPmTiles: File?,
        remotePmTilesUrl: String?,
        useRemotePmTilesStream: Boolean,
        darkMode: Boolean,
    ): MapStyleSource {
        if (localPmTiles != null && localPmTiles.exists() && localPmTiles.length() > 128L) {
            return MapStyleSource.FromJson(
                json = buildProtomapsV4StyleJson("pmtiles://file://${localPmTiles.absolutePath}", darkMode),
                labelVi = "Bản đồ offline (PMTiles)",
            )
        }
        val cleanRemote = remotePmTilesUrl?.trim().orEmpty()
        if (useRemotePmTilesStream && cleanRemote.startsWith("https://")) {
            val uri = if (cleanRemote.startsWith("pmtiles://")) cleanRemote else "pmtiles://$cleanRemote"
            return MapStyleSource.FromJson(
                json = buildProtomapsV4StyleJson(uri, darkMode),
                labelVi = "Stream PMTiles",
            )
        }
        return MapStyleSource.FromUri(
            uri = if (darkMode) OPENFREEMAP_DARK_STYLE else OPENFREEMAP_LIGHT_STYLE,
            labelVi = "Bản đồ online (OpenFreeMap)",
        )
    }

    /** Protomaps Basemaps v4 vector tile schema (`kind`, `kind_detail`, KHÔNG còn `pmap:kind`). */
    fun buildProtomapsV4StyleJson(
        sourceUrl: String,
        darkMode: Boolean,
    ): String {
        val bg = if (darkMode) "#0E1117" else "#F2EFE9"
        val water = if (darkMode) "#152B42" else "#A9D3EC"
        val landuse = if (darkMode) "#16201A" else "#DCE8D2"
        val building = if (darkMode) "#1D2430" else "#DDD7CD"
        val minorRoad = if (darkMode) "#2F394A" else "#FFFFFF"
        val majorRoad = if (darkMode) "#4E607A" else "#FBD27A"
        val highway = if (darkMode) "#E89B35" else "#F59E0B"
        val railColor = if (darkMode) "#475569" else "#94A3B8"
        val labelColor = if (darkMode) "#E5EAF2" else "#202630"
        val labelHalo = if (darkMode) "#0E1117" else "#FFFFFF"

        return """
        {
          "version": 8,
          "name": "${if (darkMode) "SOVA Go Dark" else "SOVA Go Light"}",
          "glyphs": "https://protomaps.github.io/basemaps-assets/fonts/{fontstack}/{range}.pbf",
          "sources": {
            "protomaps": {
              "type": "vector",
              "url": "$sourceUrl",
              "attribution": "© OpenStreetMap contributors, Protomaps"
            }
          },
          "layers": [
            {"id": "bg", "type": "background", "paint": {"background-color": "$bg"}},
            {"id": "earth", "type": "fill", "source": "protomaps", "source-layer": "earth", "paint": {"fill-color": "$bg"}},
            {"id": "landuse", "type": "fill", "source": "protomaps", "source-layer": "landuse", "paint": {"fill-color": "$landuse", "fill-opacity": 0.65}},
            {"id": "water", "type": "fill", "source": "protomaps", "source-layer": "water", "paint": {"fill-color": "$water"}},
            {"id": "buildings", "type": "fill", "source": "protomaps", "source-layer": "buildings", "minzoom": 13, "paint": {"fill-color": "$building"}},
            {
              "id": "roads_rail",
              "type": "line",
              "source": "protomaps",
              "source-layer": "roads",
              "filter": ["==", ["get", "kind"], "rail"],
              "paint": {"line-color": "$railColor", "line-width": 1.2, "line-dasharray": [2, 2]}
            },
            {
              "id": "roads_path",
              "type": "line",
              "source": "protomaps",
              "source-layer": "roads",
              "minzoom": 13,
              "filter": ["==", ["get", "kind"], "path"],
              "layout": {"line-cap": "round", "line-join": "round"},
              "paint": {"line-color": "$minorRoad", "line-opacity": 0.55, "line-width": ["interpolate", ["linear"], ["zoom"], 13, 0.8, 16, 2.5]}
            },
            {
              "id": "roads_minor",
              "type": "line",
              "source": "protomaps",
              "source-layer": "roads",
              "filter": ["==", ["get", "kind"], "minor_road"],
              "layout": {"line-cap": "round", "line-join": "round"},
              "paint": {"line-color": "$minorRoad", "line-width": ["interpolate", ["linear"], ["zoom"], 10, 0.7, 14, 3.2, 17, 8.5]}
            },
            {
              "id": "roads_major",
              "type": "line",
              "source": "protomaps",
              "source-layer": "roads",
              "filter": ["==", ["get", "kind"], "major_road"],
              "layout": {"line-cap": "round", "line-join": "round"},
              "paint": {"line-color": "$majorRoad", "line-width": ["interpolate", ["linear"], ["zoom"], 8, 1.1, 14, 4.8, 17, 11.5]}
            },
            {
              "id": "roads_highway",
              "type": "line",
              "source": "protomaps",
              "source-layer": "roads",
              "filter": ["==", ["get", "kind"], "highway"],
              "layout": {"line-cap": "round", "line-join": "round"},
              "paint": {"line-color": "$highway", "line-width": ["interpolate", ["linear"], ["zoom"], 5, 1.3, 14, 6.2, 17, 13.5]}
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
