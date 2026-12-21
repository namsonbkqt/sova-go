import json
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import osm_to_alerts as mod  # noqa: E402


SAMPLE_OSM_XML = """<?xml version='1.0' encoding='UTF-8'?>
<osm version="0.6">
  <node id="1" lat="21.0285" lon="105.8542">
    <tag k="enforcement" v="maxspeed"/>
    <tag k="maxspeed" v="60 km/h"/>
    <tag k="direction" v="NE"/>
  </node>
  <node id="2" lat="10.7769" lon="106.7009">
    <tag k="traffic_sign" v="VN:R.420"/>
    <tag k="maxspeed" v="50"/>
    <tag k="direction" v="180"/>
  </node>
  <node id="3" lat="16.0544" lon="108.2022">
    <tag k="barrier" v="toll_booth"/>
    <tag k="name" v="Trạm thu phí mẫu"/>
  </node>
  <node id="4" lat="16.0550" lon="108.2030">
    <tag k="highway" v="traffic_signals"/>
  </node>
  <node id="5" lat="35.6762" lon="139.6503">
    <tag k="enforcement" v="maxspeed"/>
    <tag k="maxspeed" v="60"/>
  </node>
  <node id="6" lat="21.0300" lon="105.8550">
    <tag k="amenity" v="cafe"/>
  </node>
</osm>
"""


class OsmToAlertsTest(unittest.TestCase):
    def test_parse_maxspeed(self) -> None:
        self.assertEqual(mod.parse_maxspeed("60"), 60)
        self.assertEqual(mod.parse_maxspeed("80 km/h"), 80)
        self.assertIsNone(mod.parse_maxspeed("none"))
        self.assertIsNone(mod.parse_maxspeed("250"))

    def test_parse_bearing(self) -> None:
        self.assertEqual(mod.parse_bearing("NE"), 45.0)
        self.assertEqual(mod.parse_bearing("360"), 0.0)
        self.assertIsNone(mod.parse_bearing("invalid"))

    def test_xml_conversion_filters_bounds_and_irrelevant_nodes(self) -> None:
        with tempfile.TemporaryDirectory() as tmp:
            osm_path = Path(tmp) / "sample.osm"
            out_path = Path(tmp) / "alerts.geojson"
            osm_path.write_text(SAMPLE_OSM_XML, encoding="utf-8")

            exit_code = mod.main(["--input", str(osm_path), "--output", str(out_path)])
            self.assertEqual(exit_code, 0)

            payload = json.loads(out_path.read_text(encoding="utf-8"))
            self.assertEqual(payload["type"], "FeatureCollection")
            features = payload["features"]
            # Mặc định bỏ qua đèn tín hiệu giao thông thông thường cho gọn
            self.assertEqual(len(features), 3)

            exit_with_signals = mod.main(
                ["--input", str(osm_path), "--output", str(out_path), "--include-traffic-signals"]
            )
            self.assertEqual(exit_with_signals, 0)
            features_all = json.loads(out_path.read_text(encoding="utf-8"))["features"]
            self.assertEqual(len(features_all), 4)

            by_id = {f["properties"]["id"]: f for f in features_all}
            cam = by_id["osm:node:1"]
            self.assertEqual(cam["properties"]["type"], "SPEED_CAMERA")
            self.assertEqual(cam["properties"]["speedLimitCarKmh"], 60)
            self.assertEqual(cam["properties"]["bearingDeg"], 45.0)
            self.assertEqual(cam["properties"]["source"], "OSM")
            self.assertFalse(cam["properties"]["verified"])

            res = by_id["osm:node:2"]
            self.assertEqual(res["properties"]["type"], "RESIDENTIAL_START")
            self.assertEqual(res["properties"]["bearingDeg"], 180.0)

            toll = by_id["osm:node:3"]
            self.assertEqual(toll["properties"]["type"], "TOLL_GATE")
            self.assertEqual(toll["properties"]["note"], "Trạm thu phí mẫu")

            self.assertNotIn("osm:node:5", by_id)  # Tokyo — ngoài bbox VN
            self.assertNotIn("osm:node:6", by_id)  # Quán cà phê — không phải cảnh báo


if __name__ == "__main__":
    unittest.main()
