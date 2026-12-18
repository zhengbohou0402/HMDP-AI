#!/usr/bin/env python3
"""从 OpenStreetMap（Photon 公开搜索 API，数据 © OpenStreetMap contributors, ODbL）抓取杭州主城区真实 POI。"""
import json, time, urllib.request, urllib.parse
from collections import Counter

UA = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 Chrome/126 Safari/537.36"
BBOX = "120.06,30.19,120.24,30.32"  # minLon,minLat,maxLon,maxLat (武林-西湖-钱江新城)
QUERIES = ["restaurant", "cafe", "coffee", "火锅", "烧烤", "面馆", "日本料理", "川菜", "奶茶",
           "fast food", "bar", "pub", "酒吧", "KTV", "karaoke", "健身房", "gym", "美发", "hairdresser",
           "spa", "按摩", "massage", "足疗", "游乐场", "playground"]

# OSM 标签 → tb_shop_type.id
TYPE_MAP = {
    ("amenity", "restaurant"): 1, ("amenity", "fast_food"): 1, ("amenity", "cafe"): 1,
    ("amenity", "bakery"): 1, ("amenity", "ice_cream"): 1, ("amenity", "food_court"): 1,
    ("amenity", "bar"): 8, ("amenity", "pub"): 8, ("amenity", "biergarten"): 8, ("amenity", "nightclub"): 8,
    ("amenity", "karaoke"): 2,
    ("leisure", "fitness_centre"): 4,
    ("leisure", "playground"): 7, ("leisure", "trampoline_park"): 7, ("leisure", "amusement_arcade"): 7,
    ("shop", "hairdresser"): 3, ("shop", "beauty"): 3,
    ("shop", "massage"): 5, ("leisure", "spa"): 5, ("amenity", "spa"): 5,
    ("shop", "spa"): 6,
}

def search(q):
    params = {"q": q, "lat": 30.26, "lon": 120.16, "limit": 30, "bbox": BBOX}
    url = "https://photon.komoot.io/api/?" + urllib.parse.urlencode(params)
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=25) as r:
        return json.load(r)

pois = {}
for q in QUERIES:
    try:
        res = search(q)
    except Exception as e:
        print("ERR", q, e); time.sleep(0.5); continue
    feats = res.get("features", [])
    kept = 0
    for f in feats:
        p = f.get("properties", {})
        name = (p.get("name") or "").strip()
        key = (p.get("osm_key"), p.get("osm_value"))
        if not name or key not in TYPE_MAP:
            continue
        if p.get("countrycode") not in ("CN", None):
            continue
        if p.get("city") not in ("杭州市", None):
            continue
        oid = p.get("osm_id")
        if oid in pois:
            continue
        lon, lat = f["geometry"]["coordinates"]
        pois[oid] = {
            "osm_id": oid, "osm_type": p.get("osm_type"), "name": name,
            "type_id": TYPE_MAP[key], "osm_key": key[0], "osm_value": key[1],
            "lon": lon, "lat": lat,
            "street": p.get("street") or "", "housenumber": p.get("housenumber") or "",
            "district": p.get("district") or "", "locality": p.get("locality") or "",
            "postcode": p.get("postcode") or "",
        }
        kept += 1
    print(f"{q:12s} feats={len(feats):2d} kept={kept:2d}")
    time.sleep(0.4)

out = list(pois.values())
json.dump(out, open("/tmp/osm_pois_raw.json", "w"), ensure_ascii=False, indent=1)
print("TOTAL unique:", len(out))
print(Counter(p["type_id"] for p in out))
print(Counter(p["osm_value"] for p in out).most_common(20))
