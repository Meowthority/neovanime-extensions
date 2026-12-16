#!/usr/bin/env python3
"""Build Neovanime legal-source extension APKs and repo indexes.

No Gradle/AndroidX dependency: Kotlin compiler embeddable + D8 + AAPT2.
Stub API classes are compile-only and are excluded from dex; Neovanime host
provides the real source API at runtime.
"""
import hashlib, json, os, secrets, shutil, subprocess, sys, zipfile
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
NEOVANIME = ROOT.parent
BASE_URL = os.environ.get("NEOVANIME_EXT_BASE_URL", "https://neovanime-extensions.realverizon.workers.dev").rstrip("/")
JDK = NEOVANIME / "jdk21" / "bin"
SDK = Path.home() / "workspace/meow-music/sdk"
BT = SDK / "build-tools/36.0.0"
ANDROID_JAR = SDK / "platforms/android-36/android.jar"
KOTLIN_JAR = next((NEOVANIME / ".gradle").rglob("kotlin-compiler-embeddable-2.0.21.jar"))
KOTLIN_STDLIB = next((NEOVANIME / ".gradle").rglob("kotlin-stdlib-2.0.21.jar"))
COROUTINES = next((NEOVANIME / ".gradle").rglob("kotlinx-coroutines-core-jvm-1.8.0.jar"))
TROVE = next((NEOVANIME / ".gradle").rglob("trove4j-1.0.20200330.jar"))
ANNOTATIONS = next((NEOVANIME / ".gradle").rglob("annotations-13.0.jar"))
BUILD = ROOT / "build"
REPO = ROOT / "repo"
KEYSTORE = ROOT / "neovanime-extensions.keystore"
SECRETS = ROOT / ".secrets.json"

# slug, type, lang, display name, class, home, status, color
EXTENSIONS = [
    ("muse-indonesia","anime","id","Muse Indonesia","MuseIndonesia","https://www.youtube.com/channel/UCxxnxya_32jcKj4yN1_kD7A","metadata-only",(220,38,38)),
    ("muse-id-dub","anime","id","Muse ID Dub TV","MuseIdDub","https://www.youtube.com/channel/UCp7MA1u3CgxnfRC8b20oiXw","metadata-only",(185,28,28)),
    ("muse-id-collection","anime","id","Muse ID Best Anime Collection","MuseIdCollection","https://www.youtube.com/channel/UCjcAfwNEjkXA352e2uMt5Jg","metadata-only",(234,88,12)),
    ("muse-id-wonderland","anime","id","Muse ID Wonderland","MuseIdWonderland","https://www.youtube.com/channel/UCj2wJYXvCOmdZ0UW_OO5GWw","metadata-only",(219,39,119)),
    ("ani-one-indonesia","anime","id","Ani-One Indonesia","AniOneIndonesia","https://www.youtube.com/channel/UCUn0hEbVJc273anl_0ozDMQ","metadata-only",(37,99,235)),
    ("muse-asia","anime","en","Muse Asia","MuseAsia","https://www.youtube.com/channel/UCGbshtvS9t-8CW11W7TooQg","metadata-only",(220,38,38)),
    ("ani-one-asia","anime","en","Ani-One Asia","AniOneAsia","https://www.youtube.com/channel/UC0wNSTMWIL3qaorLx0jie6A","metadata-only",(29,78,216)),
    ("archive-classic-cartoons","anime","en","Internet Archive Classic Cartoons","ArchiveClassicCartoons","https://archive.org","working",(124,58,237)),
    ("archive-pd-animation","anime","en","Internet Archive Public Domain Animation","ArchivePdAnimation","https://archive.org","working",(109,40,217)),
    ("wikimedia-animation","anime","en","Wikimedia Commons Animation","WikimediaAnimation","https://commons.wikimedia.org","working",(5,150,105)),
    ("archive-pd-comics","manga","en","Internet Archive Public Domain Comics","ArchivePdComics","https://archive.org","working",(124,58,237)),
    ("archive-golden-age-comics","manga","en","Internet Archive Golden Age Comics","ArchiveGoldenAgeComics","https://archive.org","working",(217,119,6)),
    ("archive-classic-illustrated","manga","en","Internet Archive Classic Illustrated Books","ArchiveClassicIllustrated","https://archive.org","working",(180,83,9)),
    ("wikimedia-comics","manga","en","Wikimedia Commons Comics","WikimediaComics","https://commons.wikimedia.org","working",(5,150,105)),
    ("manga-plus-id","manga","id","MANGA Plus Indonesia (Official Link)","MangaPlusId","https://mangaplus.shueisha.co.jp","metadata-only",(220,38,38)),
    ("manga-plus-en","manga","en","MANGA Plus English (Official Link)","MangaPlusEn","https://mangaplus.shueisha.co.jp","metadata-only",(220,38,38)),
    ("webtoon-id","manga","id","WEBTOON Indonesia (Official Link)","WebtoonId","https://www.webtoons.com/id","metadata-only",(22,163,74)),
    ("webtoon-en","manga","en","WEBTOON English (Official Link)","WebtoonEn","https://www.webtoons.com/en","metadata-only",(22,163,74)),
    ("tapas-en","manga","en","Tapas English (Official Link)","TapasEn","https://tapas.io","metadata-only",(219,39,119)),
]

def run(cmd, **kw):
    print("+", " ".join("[redacted]" if str(c).startswith("pass:") or len(str(c))>40 and str(c)[0].isalnum() and "/" not in str(c) and " " not in str(c) else str(c) for c in cmd))
    env = dict(os.environ); env["PATH"] = str(JDK) + ":" + env.get("PATH", "")
    subprocess.run([str(c) for c in cmd], check=True, env=env, **kw)

def source_id(name, lang):
    b = hashlib.md5(f"{name.lower()}/{lang}/1".encode()).digest()
    return int.from_bytes(b[:8], "big") & ((1 << 63) - 1)

def ensure_key():
    if KEYSTORE.exists() and SECRETS.exists():
        return json.loads(SECRETS.read_text())["password"]
    password = secrets.token_urlsafe(32)
    SECRETS.write_text(json.dumps({"password": password, "alias": "neovanime-extensions"}) + "\n")
    os.chmod(SECRETS, 0o600)
    run([JDK/"keytool", "-genkeypair", "-keystore", KEYSTORE, "-alias", "neovanime-extensions",
         "-keyalg", "RSA", "-keysize", "2048", "-validity", "10950",
         "-storepass", password, "-keypass", password,
         "-dname", "CN=Neovanime Extensions, O=Sereneova, C=ID"])
    os.chmod(KEYSTORE, 0o600)
    return password

def fingerprint(password):
    out = subprocess.check_output([str(JDK/"keytool"), "-list", "-v", "-keystore", str(KEYSTORE),
                                   "-alias", "neovanime-extensions", "-storepass", password], text=True)
    for line in out.splitlines():
        if "SHA256:" in line:
            return line.split("SHA256:",1)[1].strip().replace(":","").lower()
    raise RuntimeError("fingerprint not found")

def make_icon(path, name, color):
    path.parent.mkdir(parents=True, exist_ok=True)
    img = Image.new("RGBA", (512,512), (12,10,24,255))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([24,24,488,488], radius=96, fill=color+(255,))
    d.ellipse([86,86,426,426], outline=(255,255,255,235), width=18)
    # nova star
    cx, cy = 256, 238
    pts = [(cx,cy-118),(cx+28,cy-28),(cx+118,cy),(cx+28,cy+28),(cx,cy+118),(cx-28,cy+28),(cx-118,cy),(cx-28,cy-28)]
    d.polygon(pts, fill=(255,255,255,255))
    initials = "".join(w[0] for w in name.replace("("," ").split()[:2]).upper()
    try:
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 74)
    except Exception:
        font = ImageFont.load_default()
    d.text((256,392), initials, font=font, fill=(255,255,255,255), anchor="mm")
    img.save(path)

def manifest(ext):
    slug, typ, lang, name, cls, home, status, color = ext
    pkg = f"com.sereneova.neovanime.extension.{slug.replace('-','')}"
    full_class = f"com.sereneova.neovanime.extensions.{cls}"
    version_name = "17.1" if typ == "anime" else "1.5.1"
    if typ == "anime":
        meta = f"""
        <meta-data android:name="aniyomix.name" android:value="{name}" />
        <meta-data android:name="aniyomix.extensionLib" android:value="17" />
        <meta-data android:name="aniyomix.contentWarning" android:value="0" />
        <meta-data android:name="aniyomix.torrent" android:value="false" />
        <meta-data android:name="tachiyomi.animeextension.class" android:value="{full_class}" />
        <meta-data android:name="tachiyomi.animeextension.nsfw" android:value="0" />"""
        feature = '<uses-feature android:name="tachiyomi.animeextension" android:required="false" />'
    else:
        meta = f"""
        <meta-data android:name="tachiyomi.extension.class" android:value="{full_class}" />
        <meta-data android:name="tachiyomi.extension.nsfw" android:value="0" />"""
        feature = '<uses-feature android:name="tachiyomi.extension" android:required="false" />'
    return pkg, f"""<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="{pkg}" android:versionCode="1" android:versionName="{version_name}">
    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36" />
    <uses-permission android:name="android.permission.INTERNET" />
    {feature}
    <application android:label="{name}" android:icon="@mipmap/ic_launcher"
        android:allowBackup="false" android:supportsRtl="true">{meta}
    </application>
</manifest>
"""

def compile_dex():
    classes = BUILD / "classes"
    if classes.exists(): shutil.rmtree(classes)
    classes.mkdir(parents=True)
    sources = sorted(str(p) for p in (ROOT/"stub-api/src/main/kotlin").rglob("*.kt"))
    sources += sorted(str(p) for p in (ROOT/"src/main/kotlin").rglob("*.kt"))
    run([JDK/"java", "-cp", f"{KOTLIN_JAR}:{KOTLIN_STDLIB}:{COROUTINES}:{TROVE}:{ANNOTATIONS}", "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
         "-classpath", f"{ANDROID_JAR}:{KOTLIN_STDLIB}", "-jvm-target", "17", "-no-stdlib", "-no-reflect",
         "-d", classes] + sources)
    # Dex only our package; host provides API/stubs.
    dex_in = BUILD / "dex-in"
    if dex_in.exists(): shutil.rmtree(dex_in)
    shutil.copytree(classes/"com", dex_in/"com")
    class_files = [str(p) for p in dex_in.rglob("*.class")]
    dex_out = BUILD / "dex"
    if dex_out.exists(): shutil.rmtree(dex_out)
    dex_out.mkdir(parents=True)
    run([BT/"d8", "--lib", ANDROID_JAR, "--min-api", "26", "--output", dex_out] + class_files)
    return dex_out / "classes.dex"

def build_apk(ext, dex, password):
    slug, typ, lang, name, cls, home, status, color = ext
    pkg, mani = manifest(ext)
    work = BUILD / slug
    if work.exists(): shutil.rmtree(work)
    (work/"res/mipmap-xxxhdpi").mkdir(parents=True)
    (work/"AndroidManifest.xml").write_text(mani)
    make_icon(work/"res/mipmap-xxxhdpi/ic_launcher.png", name, color)
    # repo icon
    icon_path = REPO/typ/"icon"/f"{pkg}.png"
    make_icon(icon_path, name, color)
    compiled = work/"compiled.zip"
    run([BT/"aapt2", "compile", "--dir", work/"res", "-o", compiled])
    unsigned = work/"unsigned.apk"
    run([BT/"aapt2", "link", "-o", unsigned, "-I", ANDROID_JAR, "--manifest", work/"AndroidManifest.xml",
         "--min-sdk-version", "26", "--target-sdk-version", "36", "--version-code", "1",
         "--version-name", "17.1" if typ=="anime" else "1.5.1", compiled])
    with zipfile.ZipFile(unsigned, "a", zipfile.ZIP_DEFLATED) as z:
        z.write(dex, "classes.dex")
    aligned = work/"aligned.apk"
    run([BT/"zipalign", "-f", "4", unsigned, aligned])
    apk_name = f"neovanime-{slug}-v1.apk"
    out = REPO/typ/"apk"/apk_name
    out.parent.mkdir(parents=True, exist_ok=True)
    run([BT/"apksigner", "sign", "--ks", KEYSTORE, "--ks-key-alias", "neovanime-extensions",
         "--ks-pass", f"pass:{password}", "--key-pass", f"pass:{password}",
         "--v1-signing-enabled", "false", "--v2-signing-enabled", "true", "--v3-signing-enabled", "true",
         "--out", out, aligned])
    run([BT/"apksigner", "verify", "--verbose", out])
    return pkg, apk_name, out.stat().st_size, hashlib.sha256(out.read_bytes()).hexdigest()

def main():
    password = ensure_key()
    fp = fingerprint(password)
    dex = compile_dex()
    built = []
    for ext in EXTENSIONS:
        pkg, apk_name, size, sha = build_apk(ext, dex, password)
        slug, typ, lang, name, cls, home, status, color = ext
        built.append({**dict(zip(["slug","type","lang","name","class","home","status"], ext[:7])),
                      "package": pkg, "apk": apk_name, "bytes": size, "sha256": sha,
                      "sourceId": source_id(name, lang),
                      "apkUrl": f"{BASE_URL}/{typ}/apk/{apk_name}",
                      "iconUrl": f"{BASE_URL}/{typ}/icon/{pkg}.png"})
    # Anime new store + legacy index
    anime = [b for b in built if b["type"]=="anime"]
    manga = [b for b in built if b["type"]=="manga"]
    store = {
        "name": "Neovanime Official Extensions",
        "badgeLabel": "Neovanime",
        "signingKey": fp,
        "contact": {"website": BASE_URL, "discord": "https://discord.gg/fHRV4Nctr4"},
        "extensionList": {"extensions": [{
            "name": b["name"], "packageName": b["package"],
            "resources": {"apkUrl": b["apkUrl"], "iconUrl": b["iconUrl"]},
            "extensionLib": "17", "versionCode": 1, "versionName": "17.1",
            "contentWarning": "CONTENT_WARNING_SAFE", "isTorrent": False,
            "sources": [{"id": b["sourceId"], "name": b["name"], "language": b["lang"],
                         "homeUrl": b["home"], "mirrorUrls": [],
                         "message": "Metadata/deep-link only; playback opens on official YouTube." if b["status"]=="metadata-only" else "Working legal/public-domain source."}],
        } for b in anime]},
    }
    (REPO/"anime").mkdir(parents=True, exist_ok=True)
    (REPO/"anime/store.json").write_text(json.dumps(store, indent=2)+"\n")
    (REPO/"anime/index.json").write_text(json.dumps(store, indent=2)+"\n")
    legacy_anime = [{
        "name": b["name"], "pkg": b["package"], "apk": b["apk"], "lang": b["lang"],
        "code": 1, "version": "17.1", "nsfw": 0,
        "sources": [{"id": b["sourceId"], "lang": b["lang"], "name": b["name"], "baseUrl": b["home"]}],
    } for b in anime]
    (REPO/"anime/index.min.json").write_text(json.dumps(legacy_anime, separators=(",",":"))+"\n")
    repo_meta = {"meta": {"name": "Neovanime Official Extensions", "shortName": "Neovanime",
                          "website": BASE_URL, "signingKeyFingerprint": fp}}
    (REPO/"anime/repo.json").write_text(json.dumps(repo_meta, indent=2)+"\n")
    legacy_manga = [{
        "name": b["name"], "pkg": b["package"], "apk": b["apk"], "lang": b["lang"],
        "code": 1, "version": "1.5.1", "nsfw": 0,
        "sources": [{"id": b["sourceId"], "lang": b["lang"], "name": b["name"], "baseUrl": b["home"]}],
    } for b in manga]
    (REPO/"manga").mkdir(parents=True, exist_ok=True)
    (REPO/"manga/index.min.json").write_text(json.dumps(legacy_manga, separators=(",",":"))+"\n")
    (REPO/"manga/index.json").write_text(json.dumps(legacy_manga, indent=2)+"\n")
    (REPO/"manga/repo.json").write_text(json.dumps(repo_meta, indent=2)+"\n")
    catalog = {"name": "Neovanime Official Extensions", "baseUrl": BASE_URL, "logoUrl": f"{BASE_URL}/logo.png",
               "signingKeyFingerprint": fp, "extensions": built}
    (REPO/"catalog.json").write_text(json.dumps(catalog, indent=2)+"\n")
    (ROOT/"build-report.json").write_text(json.dumps(catalog, indent=2)+"\n")
    print(json.dumps({"baseUrl": BASE_URL, "fingerprint": fp, "count": len(built),
                      "anime": len(anime), "manga": len(manga),
                      "totalBytes": sum(b["bytes"] for b in built)}, indent=2))

if __name__ == "__main__":
    main()
