import datetime, json, urllib.request

HEADERS = {"User-Agent": "VietTruyenAI-LiveBot/7.0"}

def fetch_md(url):
    req = urllib.request.Request(url, headers=HEADERS)
    with urllib.request.urlopen(req, timeout=20) as r:
        return json.loads(r.read().decode("utf-8"))

def normalize(items):
    out = []
    for m in items or []:
        a = m.get("attributes") or {}
        t_obj = a.get("title") or {}
        title = t_obj.get("vi") or t_obj.get("en") or (next(iter(t_obj.values()), "Manga") if t_obj else "Manga")
        d_obj = a.get("description") or {}
        desc = d_obj.get("vi") or d_obj.get("en") or (next(iter(d_obj.values()), "") if d_obj else "")
        cover = ""
        for rel in m.get("relationships") or []:
            if rel.get("type") == "cover_art":
                fn = (rel.get("attributes") or {}).get("fileName")
                if fn:
                    cover = f"https://uploads.mangadex.org/covers/{m['id']}/{fn}.256.jpg"
        tags = [(t.get("attributes", {}).get("name", {}).get("en") or "").lower() for t in (a.get("tags") or [])]
        out.append({
            "id": m["id"],
            "source": "mangadex",
            "title": title,
            "desc": desc[:260],
            "lang": (a.get("originalLanguage") or "JP").upper(),
            "status": a.get("status") or "ongoing",
            "tags": tags,
            "cover": cover
        })
    return out

trending = normalize(fetch_md("https://api.mangadex.org/manga?limit=24&includes[]=cover_art&order[followedCount]=desc").get("data"))
latest = normalize(fetch_md("https://api.mangadex.org/manga?limit=24&includes[]=cover_art&order[latestUploadedChapter]=desc").get("data"))

now_vn = (datetime.datetime.utcnow() + datetime.timedelta(hours=7)).strftime("%H:%M %d/%m/%Y")
payload = {"updatedAt": now_vn, "trending": trending, "latest": latest}
with open("data/live-feed.json", "w", encoding="utf-8") as f:
    json.dump(payload, f, ensure_ascii=False, indent=2)
print(f"Updated live-feed.json: {len(trending)} trending, {len(latest)} latest at {now_vn}")
