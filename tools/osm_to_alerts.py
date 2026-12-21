#!/usr/bin/env python3
"""Chuyển dữ liệu OpenStreetMap (.osm XML hoặc .osm.pbf nếu có gói osmium)
thành GeoJSON chuẩn để nhập vào SOVA Go (`alerts-db`).

Chỉ sử dụng dữ liệu mở OpenStreetMap (ODbL). Không phụ thuộc thư viện ngoài
khi đọc file `.osm` XML; cần `pip install osmium` nếu đọc `.osm.pbf`.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any

VN_MIN_LON, VN_MIN_LAT, VN_MAX_LON, VN_MAX_LAT = 102.0, 6.4, 118.0, 23.6
MAXSPEED_RE = re.compile(r"^\s*(\d{2,3})\s*(?:km/h)?\s*$", re.IGNORECASE)
DIRECTION_CARDINAL = {
    "N": 0.0,
    "NE": 45.0,
    "E": 90.0,
    "SE": 135.0,
    "S": 180.0,
    "SW": 225.0,
    "W": 270.0,
    "NW": 315.0,
}


def parse_maxspeed(value: str | None) -> int | None:
    if not value:
        return None
    match = MAXSPEED_RE.match(value)
    if not match:
        return None
    speed = int(match.group(1))
    return speed if 10 <= speed <= 140 else None


def parse_bearing(value: str | None) -> float | None:
    if not value:
        return None
    cleaned = value.strip().upper()
    if cleaned in DIRECTION_CARDINAL:
        return DIRECTION_CARDINAL[cleaned]
    try:
        deg = float(cleaned)
        if 0.0 <= deg <= 360.0:
            return deg % 360.0
    except ValueError:
        return None
    return None


def in_vietnam_bounds(lat: float, lon: float) -> bool:
    return VN_MIN_LAT <= lat <= VN_MAX_LAT and VN_MIN_LON <= lon <= VN_MAX_LON


def classify_node(tags: dict[str, str]) -> tuple[str, int | None, int | None, str | None] | None:
    """Trả về (alert_type, car_limit, moto_limit, note) hoặc None nếu không cần."""
    if not tags:
        return None

    enforcement = tags.get("enforcement", "").lower()
    man_made = tags.get("man_made", "").lower()
    camera_type = tags.get("camera:type", "").lower()
    traffic_sign = tags.get("traffic_sign", "").upper()
    zone_traffic = tags.get("zone:traffic", "").lower()

    car_limit = parse_maxspeed(tags.get("maxspeed"))
    moto_limit = parse_maxspeed(tags.get("maxspeed:motorcycle")) or car_limit

    if enforcement == "maxspeed" or ("speed" in camera_type and man_made == "surveillance"):
        return ("SPEED_CAMERA", car_limit, moto_limit, tags.get("note") or "Camera tốc độ (OSM)")

    if enforcement == "traffic_signals" or tags.get("highway") == "speed_camera":
        if enforcement == "traffic_signals":
            return ("RED_LIGHT_CAMERA", None, None, tags.get("note") or "Camera đèn đỏ (OSM)")
        return ("SPEED_CAMERA", car_limit, moto_limit, tags.get("note") or "Camera tốc độ (OSM)")

    if "VN:R.420" in traffic_sign or zone_traffic == "vn:urban":
        return ("RESIDENTIAL_START", car_limit, moto_limit, "Vào khu dân cư (OSM)")

    if "VN:R.421" in traffic_sign or zone_traffic == "vn:rural":
        return ("RESIDENTIAL_END", car_limit, moto_limit, "Hết khu dân cư (OSM)")

    if "VN:P.125" in traffic_sign:
        return ("NO_OVERTAKING", None, None, "Cấm vượt (OSM)")

    if "VN:DP.133" in traffic_sign:
        return ("NO_OVERTAKING_END", None, None, "Hết cấm vượt (OSM)")

    if tags.get("barrier") == "toll_booth":
        name = tags.get("name")
        return ("TOLL_GATE", None, None, name or "Trạm thu phí (OSM)")

    if tags.get("railway") == "level_crossing":
        return ("RAILWAY_CROSSING", None, None, tags.get("name") or "Giao cắt đường sắt (OSM)")

    if tags.get("highway") == "traffic_signals":
        return ("TRAFFIC_SIGNAL", None, None, None)

    if car_limit is not None and (
        tags.get("highway") == "maxspeed"
        or "maxspeed" in traffic_sign.lower()
        or "VN:P.127" in traffic_sign
    ):
        return ("SPEED_LIMIT", car_limit, moto_limit, tags.get("note"))

    return None


def make_feature(
    osm_id: str | int,
    lat: float,
    lon: float,
    alert_type: str,
    car_limit: int | None,
    moto_limit: int | None,
    bearing_deg: float | None,
    note: str | None,
) -> dict[str, Any]:
    return {
        "type": "Feature",
        "geometry": {
            "type": "Point",
            "coordinates": [round(lon, 6), round(lat, 6)],
        },
        "properties": {
            "id": f"osm:node:{osm_id}",
            "type": alert_type,
            "bearingDeg": bearing_deg,
            "speedLimitCarKmh": car_limit,
            "speedLimitMotoKmh": moto_limit,
            "source": "OSM",
            "verified": False,
            "note": note,
        },
    }


def parse_osm_xml(path: Path) -> list[dict[str, Any]]:
    features: list[dict[str, Any]] = []
    for _event, elem in ET.iterparse(path, events=("end",)):
        if elem.tag != "node":
            continue
        try:
            lat = float(elem.attrib["lat"])
            lon = float(elem.attrib["lon"])
            node_id = elem.attrib["id"]
        except (KeyError, ValueError):
            elem.clear()
            continue

        if not in_vietnam_bounds(lat, lon):
            elem.clear()
            continue

        tags = {
            child.attrib["k"]: child.attrib["v"]
            for child in elem.findall("tag")
            if "k" in child.attrib and "v" in child.attrib
        }
        classified = classify_node(tags)
        if classified is not None:
            alert_type, car_limit, moto_limit, note = classified
            bearing = parse_bearing(tags.get("direction"))
            features.append(
                make_feature(node_id, lat, lon, alert_type, car_limit, moto_limit, bearing, note)
            )
        elem.clear()
    return features


def parse_osm_pbf(path: Path) -> list[dict[str, Any]]:
    try:
        import osmium  # type: ignore[import-not-found]
    except ImportError as exc:
        raise RuntimeError(
            "Để đọc file .osm.pbf, vui lòng cài đặt gói osmium: pip install osmium"
        ) from exc

    features: list[dict[str, Any]] = []

    class Handler(osmium.SimpleHandler):  # type: ignore[misc]
        def node(self, n: Any) -> None:
            if not n.tags:
                return
            lat = n.location.lat
            lon = n.location.lon
            if not in_vietnam_bounds(lat, lon):
                return
            tags = {t.k: t.v for t in n.tags}
            classified = classify_node(tags)
            if classified is None:
                return
            alert_type, car_limit, moto_limit, note = classified
            bearing = parse_bearing(tags.get("direction"))
            features.append(
                make_feature(n.id, lat, lon, alert_type, car_limit, moto_limit, bearing, note)
            )

    Handler().apply_file(str(path), locations=False)
    return features


def build_geojson(features: list[dict[str, Any]]) -> dict[str, Any]:
    return {
        "type": "FeatureCollection",
        "metadata": {
            "attribution": "© OpenStreetMap contributors (ODbL)",
            "count": len(features),
        },
        "features": features,
    }


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Lọc điểm cảnh báo giao thông từ dữ liệu OpenStreetMap sang GeoJSON SOVA Go."
    )
    parser.add_argument("--input", required=True, type=Path, help="Đường dẫn .osm hoặc .osm.pbf")
    parser.add_argument("--output", required=True, type=Path, help="File GeoJSON đầu ra")
    args = parser.parse_args(argv)

    if not args.input.exists():
        print(f"Không tìm thấy file đầu vào: {args.input}", file=sys.stderr)
        return 1

    suffix = args.input.name.lower()
    if suffix.endswith(".pbf"):
        features = parse_osm_pbf(args.input)
    else:
        features = parse_osm_xml(args.input)

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("w", encoding="utf-8") as fh:
        json.dump(build_geojson(features), fh, ensure_ascii=False, indent=2)

    print(f"Đã xuất {len(features)} điểm cảnh báo vào {args.output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
