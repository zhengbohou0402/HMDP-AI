#!/usr/bin/env python3
"""用 Vertex AI（gemini-4-hydrogen）为灌入的新店铺生成探店笔记，写入 tb_blog。"""
import json, os, subprocess, urllib.request, urllib.parse, random, time

ADC = json.load(open(os.path.expanduser("~/.config/gcloud/application_default_credentials.json")))

def token():
    data = urllib.parse.urlencode({
        "client_id": ADC["client_id"], "client_secret": ADC["client_secret"],
        "refresh_token": ADC["refresh_token"], "grant_type": "refresh_token"}).encode()
    r = urllib.request.urlopen(urllib.request.Request("https://oauth2.googleapis.com/token", data=data), timeout=25)
    return json.load(r)["access_token"]

TOK = token()
URL = "https://aiplatform.googleapis.com/v1/projects/rag-fist/locations/global/endpoints/openapi/chat/completions"

def gen_blog(shop):
    prompt = (f"为这家店写一篇探店笔记（模拟真实用户口吻，小红书风格，80~120字，2~3句话），"
              f"店名：{shop['name']}，地址：{shop['area']} {shop['address']}，人均约{shop['avg_price']}元。"
              f"只输出 JSON：{{\"title\":\"标题(15字内)\",\"content\":\"正文\"}}，不要输出其他内容。")
    body = {"model": "google/gemini-4-hydrogen", "messages": [
        {"role": "user", "content": prompt}], "max_tokens": 2048, "temperature": 0.9}
    req = urllib.request.Request(URL, data=json.dumps(body).encode(),
                                 headers={"Authorization": "Bearer " + TOK, "Content-Type": "application/json"})
    r = json.load(urllib.request.urlopen(req, timeout=60))
    txt = r["choices"][0]["message"]["content"].strip()
    if txt.startswith("```"):
        txt = txt.strip("`").split("\n", 1)[1]
    txt = txt[txt.find("{"): txt.rfind("}") + 1]
    return json.loads(txt)

shops = json.load(open("/tmp/seed_shops.json"))
random.seed(20261218)
picks = []
by_type = {}
for i, s in enumerate(shops):
    by_type.setdefault(s["type_id"], []).append((15 + i, s))
for t, n in [(1, 8), (8, 2), (3, 2), (4, 1)]:
    pool = by_type.get(t, [])
    random.shuffle(pool)
    picks += pool[:n]

users = [1, 2, 5]
sql = ["SET NAMES utf8mb4;", "USE hmdp;"]
for shop_id, s in picks:
    try:
        blog = gen_blog(s)
    except Exception as e:
        print("skip", s["name"], e)
        continue
    title = blog["title"].replace("'", "\\'")
    content = blog["content"].replace("'", "\\'")
    liked = random.randint(5, 180)
    comments = random.randint(0, 40)
    sql.append("INSERT INTO tb_blog (shop_id, user_id, title, images, content, liked, comments) VALUES "
               f"({shop_id}, {random.choice(users)}, '{title}', '', '{content}', {liked}, {comments});")
    print("OK", shop_id, s["name"], "->", blog["title"])
    time.sleep(0.5)

open("/tmp/seed_blogs.sql", "w").write("\n".join(sql) + "\n")
print("blogs:", len(sql) - 2)
