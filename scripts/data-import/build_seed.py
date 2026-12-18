#!/usr/bin/env python3
"""把 OSM 抓到的真实 POI（名称/地址/坐标/分类）整理成 tb_shop 的 INSERT SQL。
来源：OpenStreetMap（Nominatim 公开 API），数据 © OpenStreetMap contributors, ODbL。
说明：评分 / 人均 / 销量 / 评论数为演示用确定性伪随机值（按店名 hash 生成，可复现），非真实点评数据。
"""
import json, hashlib, glob, os, re

FILES = [
    ("/tmp/n_restaurant.json", 1), ("/tmp/n_cafe.json", 1), ("/tmp/n_美食.json", 1),
    ("/tmp/n_烧烤.json", 1), ("/tmp/n_火锅.json", 1), ("/tmp/nn_coffee2.json", 1),
    ("/tmp/n_bar.json", 8), ("/tmp/nn_bar2.json", 8),
    ("/tmp/nn_gym.json", 4), ("/tmp/nn_hair.json", 3), ("/tmp/nn_hair2.json", 3), ("/tmp/nn_beauty.json", 3),
    ("/tmp/nn_massage.json", 5), ("/tmp/nn_foot.json", 5), ("/tmp/nn_play.json", 7), ("/tmp/nn_kids.json", 7),
]
ALLOWED = {
    1: {("amenity", "restaurant"), ("amenity", "cafe"), ("amenity", "fast_food"), ("amenity", "food_court"), ("shop", "bakery"), ("amenity", "ice_cream")},
    8: {("amenity", "bar"), ("amenity", "pub"), ("amenity", "nightclub")},
    4: {("leisure", "fitness_centre"), ("leisure", "sports_centre")},
    3: {("shop", "hairdresser"), ("shop", "beauty")},
    5: {("shop", "massage"), ("leisure", "spa"), ("amenity", "spa"), ("shop", "spa")},
    7: {("leisure", "playground"), ("leisure", "trampoline_park"), ("shop", "toys"), ("tourism", "theme_park")},
}
GENERIC = {"健身房", "游乐场", "足疗", "按摩", "美发", "餐馆", "餐厅", "咖啡", "美容", "酒吧", "理发", "理发店", "美容美发", "茶餐厅"}
BAD_SUB = ("美食街", "学校", "医院", "小区", "食堂", "酒店", "大厦", "步行街")

def hnum(*parts):
    v = int(hashlib.md5("|".join(parts).encode()).hexdigest()[:8], 16)
    return v

def price_range(t):
    return {1: (45, 168), 8: (98, 228), 4: (39, 128), 3: (58, 198), 5: (88, 198), 7: (48, 128)}[t]

rows, seen = [], set()
for path, default_type in FILES:
    if not os.path.exists(path):
        continue
    try:
        data = json.load(open(path))
    except Exception:
        continue
    for x in data:
        cat, typ = x.get("category"), x.get("type")
        name = re.sub(r"\s+", " ", (x.get("name") or "").strip())
        if not name or len(name) < 2 or name in GENERIC:
            continue
        if any(b in name for b in BAD_SUB):
            continue
        t = default_type
        if (cat, typ) not in ALLOWED.get(t, set()):
            # 允许有 cross-type 更正
            hit = [k for k, v in ALLOWED.items() if (cat, typ) in v and k == 1]
            if not hit:
                continue
            t = hit[0]
        addr = x.get("address") or {}
        district = addr.get("district") or addr.get("city_district") or addr.get("suburb") or ""
        street = addr.get("road") or ""
        hn = addr.get("house_number") or ""
        address = (street + hn) if street else ""
        if not address:
            parts = [p.strip() for p in (x.get("display_name") or "").split(",")]
            parts = [p for p in parts if p and p != name and not p.startswith("杭州") and not p.startswith("浙江") and not p.startswith("中国")]
            address = "".join(parts[:2])
        area = district[:20] if district else "杭州"
        key = (name, address)
        if key in seen:
            continue
        seen.add(key)
        seed = hnum(name, address)
        lo, hi = price_range(t)
        avg_price = lo + seed % (hi - lo + 1)
        sold = 120 + (seed >> 3) % 8800
        comments = 80 + (seed >> 7) % 4200
        score = 36 + (seed >> 11) % 14  # 3.6 ~ 4.9
        if score > 50:
            score = 50
        open_hours = (x.get("extratags") or {}).get("opening_hours") or "10:00-22:00"
        if len(open_hours) > 30 or not re.match(r"^[\dA-Za-z:,\- ]+$", open_hours):
            open_hours = "10:00-22:00"
        rows.append({
            "name": name[:120], "type_id": t, "images": "", "area": area, "address": address[:200],
            "x": float(x["lon"]), "y": float(x["lat"]), "avg_price": avg_price,
            "sold": sold, "comments": comments, "score": score, "open_hours": open_hours,
        })

# 各分类限量，避免单一分类刷屏
CAP = {1: 30, 8: 6, 4: 5, 3: 6, 5: 5, 7: 3}
by_type, out = {}, []
for r in rows:
    by_type.setdefault(r["type_id"], [])
    if len(by_type[r["type_id"]]) < CAP[r["type_id"]]:
        by_type[r["type_id"]].append(r)
        out.append(r)

def esc(s):
    return s.replace("\\", "\\\\").replace("'", "\\'")

lines = ["SET NAMES utf8mb4;", "USE hmdp;"]
for r in out:
    lines.append(
        "INSERT INTO tb_shop (name, type_id, images, area, address, x, y, avg_price, sold, comments, score, open_hours) VALUES ("
        f"'{esc(r['name'])}', {r['type_id']}, '', '{esc(r['area'])}', '{esc(r['address'])}', "
        f"{r['x']:.7f}, {r['y']:.7f}, {r['avg_price']}, {r['sold']}, {r['comments']}, {r['score']}, '{esc(r['open_hours'])}');"
    )
open("/tmp/seed_shops.sql", "w").write("\n".join(lines) + "\n")
json.dump(out, open("/tmp/seed_shops.json", "w"), ensure_ascii=False, indent=1)
from collections import Counter
print("rows:", len(out), Counter(r["type_id"] for r in out))
for r in out[:6]:
    print(" ", r["name"], "|", r["area"], "|", r["address"], "|", r["avg_price"], r["score"])
