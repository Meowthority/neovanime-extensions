#!/usr/bin/env python3
"""Live endpoint checks mirroring the extension sources. No scraping of commercial viewers."""
import json, re, sys
import requests

UA = {"User-Agent": "Neovanime/1.1 (Sereneova; legal-source extension test)"}
S = requests.Session(); S.headers.update(UA)

def check(name, fn):
    try:
        detail = fn()
        print(f"PASS {name}: {detail}")
        return True
    except Exception as e:
        print(f"FAIL {name}: {e}")
        return False

def youtube(channel_id):
    def fn():
        r = S.get(f"https://www.youtube.com/feeds/videos.xml?channel_id={channel_id}", timeout=30)
        r.raise_for_status()
        titles = re.findall(r"<title>(.*?)</title>", r.text)
        assert len(titles) > 2, titles
        return f"{titles[0]} / {len(titles)-1} feed videos / latest: {titles[1][:80]}"
    return fn

def archive_search(query):
    def fn():
        r = S.get("https://archive.org/advancedsearch.php", params={
            "q": query, "fl[]": ["identifier", "title", "licenseurl"], "rows": 5,
            "page": 1, "sort[]": "downloads desc", "output": "json"}, timeout=30)
        r.raise_for_status(); docs = r.json()["response"]["docs"]
        assert docs and all("publicdomain" in (d.get("licenseurl") or "") for d in docs)
        return f"{len(docs)} PD items, first {docs[0]['identifier']}"
    return fn

def archive_anime_playback():
    q = "collection:classic_cartoons AND mediatype:movies AND licenseurl:*publicdomain*"
    r = S.get("https://archive.org/advancedsearch.php", params={
        "q": q, "fl[]": ["identifier", "title", "licenseurl"], "rows": 1,
        "sort[]": "downloads desc", "output": "json"}, timeout=30); r.raise_for_status()
    ident = r.json()["response"]["docs"][0]["identifier"]
    meta = S.get(f"https://archive.org/metadata/{ident}", timeout=30).json()
    mp4 = [f["name"] for f in meta["files"] if f["name"].lower().endswith(".mp4")]
    assert mp4
    url = f"https://archive.org/download/{ident}/{requests.utils.quote(mp4[0])}"
    h = S.head(url, timeout=30, allow_redirects=True)
    return f"{ident} mp4={mp4[0]} HEAD {h.status_code} {h.headers.get('content-type')} {h.headers.get('content-length')}"

def archive_manga_pages():
    q = "collection:comics AND mediatype:texts AND licenseurl:*publicdomain* AND year:[1900 TO 1959]"
    r = S.get("https://archive.org/advancedsearch.php", params={
        "q": q, "fl[]": ["identifier", "title", "licenseurl"], "rows": 1,
        "sort[]": "downloads desc", "output": "json"}, timeout=30); r.raise_for_status()
    ident = r.json()["response"]["docs"][0]["identifier"]
    url = f"https://archive.org/download/{ident}/page/n1_w1200.jpg"
    h = S.head(url, timeout=30, allow_redirects=True)
    assert h.status_code == 200 and "image" in (h.headers.get("content-type") or "")
    return f"{ident} page image HEAD {h.status_code} {h.headers.get('content-type')} {h.headers.get('content-length')}"

def wikimedia(search, mime_prefix):
    def fn():
        r = S.get("https://commons.wikimedia.org/w/api.php", params={
            "action": "query", "format": "json", "generator": "search",
            "gsrsearch": search, "gsrnamespace": 6, "gsrlimit": 10,
            "prop": "imageinfo", "iiprop": "url|mime|extmetadata", "iiurlwidth": 480}, timeout=30)
        r.raise_for_status(); pages = (r.json().get("query") or {}).get("pages") or {}
        good = []
        for p in pages.values():
            info = (p.get("imageinfo") or [{}])[0]
            lic = ((info.get("extmetadata") or {}).get("LicenseShortName") or {}).get("value", "")
            if (info.get("mime") or "").startswith(mime_prefix) and ("CC" in lic or "Public domain" in lic or "PD" in lic):
                good.append((p.get("title"), lic))
        assert good
        return f"{len(good)} CC/PD {mime_prefix} items, first {good[0]}"
    return fn

def official_link(url):
    def fn():
        r = S.get(url, timeout=30, allow_redirects=True)
        assert r.status_code < 400, r.status_code
        return f"{r.status_code} {r.url}"
    return fn

def main():
    results = []
    for name, cid in [
        ("Muse Indonesia RSS", "UCxxnxya_32jcKj4yN1_kD7A"),
        ("Muse ID Dub TV RSS", "UCp7MA1u3CgxnfRC8b20oiXw"),
        ("Muse ID Collection RSS", "UCjcAfwNEjkXA352e2uMt5Jg"),
        ("Muse ID Wonderland RSS", "UCj2wJYXvCOmdZ0UW_OO5GWw"),
        ("Ani-One Indonesia RSS", "UCUn0hEbVJc273anl_0ozDMQ"),
        ("Muse Asia RSS", "UCGbshtvS9t-8CW11W7TooQg"),
        ("Ani-One Asia RSS", "UC0wNSTMWIL3qaorLx0jie6A"),
    ]:
        results.append(check(name, youtube(cid)))
    results.append(check("Archive classic cartoons search", archive_search(
        "collection:classic_cartoons AND mediatype:movies AND licenseurl:*publicdomain*")))
    results.append(check("Archive PD animation search", archive_search(
        "mediatype:movies AND licenseurl:*publicdomain* AND (subject:animation OR subject:cartoon) AND year:[1900 TO 1969]")))
    results.append(check("Archive anime MP4 playback URL", archive_anime_playback))
    results.append(check("Archive PD comics search", archive_search(
        "collection:comics AND mediatype:texts AND licenseurl:*publicdomain* AND year:[1900 TO 1959]")))
    results.append(check("Archive manga page image", archive_manga_pages))
    results.append(check("Wikimedia animation API", wikimedia("animated film filetype:video", "video/")))
    results.append(check("Wikimedia comics API", wikimedia("comic strip filetype:bitmap", "image/")))
    for name, url in [
        ("MANGA Plus catalogue link", "https://mangaplus.shueisha.co.jp/manga_list/completed"),
        ("WEBTOON ID link", "https://www.webtoons.com/id/originals"),
        ("WEBTOON EN link", "https://www.webtoons.com/en/collection/live-laugh-binge/1190"),
        ("Tapas link", "https://tapas.io"),
    ]:
        results.append(check(name, official_link(url)))
    print(f"{sum(results)}/{len(results)} live checks passed")
    return 0 if all(results) else 1

if __name__ == "__main__":
    sys.exit(main())
