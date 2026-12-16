# Neovanime Official Extensions

![Neovanime logo](assets/neovanime-logo/adaptive-icon-1024.png)

Legal/free and officially licensed sources only for **Neovanime** by **Sereneova**.
No pirate/unlicensed scrapers, no DRM/paywall/region-lock bypass, no credential harvesting.

## Add this repo in Neovanime

Anime extension store (new store-v2 JSON):

```text
https://neovanime-extensions.realverizon.workers.dev/anime/store.json
```

Anime legacy repo base (if the app asks for a repo/index URL):

```text
https://neovanime-extensions.realverizon.workers.dev/anime/index.min.json
```

Manga extension repo:

```text
https://neovanime-extensions.realverizon.workers.dev/manga/index.min.json
```

Catalog / branding:

```text
https://neovanime-extensions.realverizon.workers.dev/catalog.json
https://neovanime-extensions.realverizon.workers.dev/logo.png
```

After adding the store/repo, Neovanime trusts extensions signed with the Neovanime
extension key whose SHA-256 fingerprint is published in `catalog.json`,
`anime/store.json`, `anime/repo.json`, and `manga/repo.json`.

## Extensions (19)

### Anime — Indonesian (`id`), metadata/deep-link to official YouTube

- Muse Indonesia
- Muse ID Dub TV
- Muse ID Best Anime Collection
- Muse ID Wonderland
- Ani-One Indonesia

Playback stays on official YouTube. Neovanime does not extract YouTube streams.
Catalog/search/details/episodes come from the channels' public RSS feeds; episode
summaries contain the official watch link. Availability, subtitles, membership,
and territory rules are per video on YouTube.

### Anime — English (`en`)

- Muse Asia — metadata/deep-link to official YouTube
- Ani-One Asia — metadata/deep-link to official YouTube
- Internet Archive Classic Cartoons — working, direct public-domain MP4
- Internet Archive Public Domain Animation — working, direct public-domain MP4
- Wikimedia Commons Animation — working, direct CC/PD video

Archive items are filtered to explicit public-domain/CC0 licence metadata and
re-checked in details/episode loading before playback.

### Manga/comics — English (`en`), working in-app reading

- Internet Archive Public Domain Comics
- Internet Archive Golden Age Comics
- Internet Archive Classic Illustrated Books
- Wikimedia Commons Comics

Archive manga/comics are filtered to explicit public-domain/CC0 licence metadata
and re-checked before page images are returned.

### Manga — official-link only

- MANGA Plus Indonesia (Official Link) — `id`
- MANGA Plus English (Official Link) — `en`
- WEBTOON Indonesia (Official Link) — `id`
- WEBTOON English (Official Link) — `en`
- Tapas English (Official Link) — `en`

These are metadata/deep-link extensions. Reading opens on the official platform;
Neovanime does not extract pages or bypass account, coin, Fast Pass, subscription,
or region rules. Note: research on 2026-12-16 found Tapas is scheduled to close
2027-03-31, so that link extension should be removed or replaced before then.

## Excluded / not implemented

- Pirate/unlicensed anime/manga sites and scanlation sources: excluded by scope.
- Bstation/Bilibili.tv, iQIYI, WeTV, Vidio: licensed catalogs, but playback is in
  their own players with VIP/geo/DRM/account gates and no verified public playback
  API. Not implemented as extractors. Bilibili UGC `/video/` must not be ingested
  because it includes pirated reuploads; only official `/play/` deep-links would be
  acceptable in a future curated version.
- RetroCrush, AsianCrush, Tubi, Pluto TV, FilmRise, Popcornflix: excluded for an
  Indonesia-first repo due to geo availability and/or negligible anime.
- Kakao Webtoon Indonesia, CIAYO Comics, comico ID: discontinued/dead for Indonesia.
- VIZ/Shonen Jump: region-excludes Indonesia.
- MangaDex and similar scanlation aggregators: excluded.

## Build

Requirements already present in this workspace: JDK 21, Android SDK build-tools
36.0.0, Kotlin compiler embeddable + stdlib/coroutines/trove/annotations jars in the
Neovanime Gradle cache, Python 3 with Pillow.

```bash
python3 tools/build_extensions.py
python3 tools/deploy_cloudflare.py
python3 tools/test_live.py
```

The build compiles Kotlin sources against compile-only stub API classes in
`stub-api/`; stubs are excluded from extension dex files because Neovanime provides
the real source API at runtime. Anime extensions target extension lib 17
(`aniyomix.extensionLib=17`, versionName `17.1`). Manga extensions target lib 1.5
(versionName `1.5.1`).

Signing: all extension APKs are signed with one dedicated Neovanime extension
keystore (`neovanime-extensions.keystore`, gitignored) with its password in
`.secrets.json` (gitignored, mode 600). Never commit or print either. Losing this
key means future updates will not be trusted as the same signer.

Hosting: Cloudflare Worker `neovanime-extensions` + KV namespace
`neovanime-extensions-db` serve `repo/` at
`https://neovanime-extensions.realverizon.workers.dev`.

## Logo / branding

Serene supplied the Neovanime logo on 2026-12-16: white/red stylized N with red
orbit swoosh on black. Prepared assets are in `assets/neovanime-logo/`:

- `neovanime-logo-original.jpg` — exact supplied file
- `neovanime-logo-1024.png` — square logo
- `adaptive-icon-1024.png` — black background, logo inside adaptive safe zone
- `adaptive-foreground-1024.png` — transparent foreground, orbit not clipped
- `monochrome-1024.png` — white silhouette for themed/monochrome icon
- `notification-96.png` — notification silhouette
- `splash-1024.png` — splash artwork
- `header-1600x900.png` — wide header/About artwork
- `neovanime-logo-transparent-crop.png` — cropped transparent logo

Theme direction for Neovanime v1.1: black/near-black surfaces, white text, red
accent used sparingly for primary actions, selection, progress, and brand moments.
Do not flood the UI red. Audit launcher, adaptive, monochrome, notification,
splash, header, About, settings, and onboarding so no old violet/sakura nova-N
remains visible.

## Push to GitHub later

GitHub App cannot create repositories. Serene needs to create the GitHub repo first,
for example `Meowthority/neovanime-extensions`, then:

```bash
cd ~/workspace/neovanime/extensions
git remote add origin https://github.com/Meowthority/neovanime-extensions.git
git branch -M main
git push -u origin main
```

Do not push `.secrets.json`, `neovanime-extensions.keystore`, or `build/`.
They are listed in `.gitignore`.

## Licence

Extension source code in this repository is Sereneova's own code, provided under
Apache License 2.0. Source API class names/signatures are used only for
interoperability with Neovanime's extension loader. Content remains owned by its
respective licensors/rights holders; public-domain/CC items keep their stated
licences.
