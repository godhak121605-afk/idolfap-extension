# IdolFap — Mihon / Tachiyomi / Tachimanga extension

Self-hostable extension repo for [idolfap.com](https://idolfap.com).

- Package: `eu.kanade.tachiyomi.extension.all.idolfap`
- Source: `IdolFap` (`lang = all`, NSFW on by default, `nsfw = 1`)
- Source id: `5571223948171201` (hardcoded with `override val id`; this id is not the MD5 id that `IdolFap/all/1` would produce)
- Version: `versionId = 5`, `versionName = 1.0.4`
- Android: `idolfap-v1.0.4.apk` (Mihon / Tachiyomi / Tachimanga on Android)
- iOS: `idolfap-tachimanga-v1.0.4.jar` (Tachimanga on iPhone / iPad)

## How the source is organized (OnlyHaven-style)

- **Creator = manga entry, post = chapter.** The creator page (`/creator/<name>/`) and the idol/group page
  (`/idols/<slug>/`) are manga entries. Each post (`/post/<id>/`) is a chapter of that entry.
- **Popular / Latest** list creators from the site feed, newest first, one entry per creator, with the next
  feed page for more.
- **Search** uses the site name search (`/search.php`) and shows idols with their avatar. Empty search lists
  the idol A–Z index with `/img/<slug>.png` avatars. The **Tag** filter maps a name search to
  `/tag/<idol>/<tag>/`.
- **Creator / idol details** load the avatar and name (and for idols: description and tags).
- **Chapters** are the posts of that creator/idol, paginated 15 posts per page, with unique descending
  chapter numbers so posts are not merged. Video posts keep the `.mp4` URL plus "Open in WebView" in the
  chapter name.
- **Settings:** `Posts to load` limits how many listing pages of posts are fetched (1–25 pages, or All).
  Default is 2 pages (30 posts).
- **Page count:** the Next link points to the last page (e.g. `/page/221/`), not the next page. The chapter
  loop follows page + 1 until that last page, the page limit, or no Next link is left.
- **Search request:** multipart POST to `/search.php` with `search`, `action=search`, `json=true` (the same
  fields and FormData body as the site search box), plus `Origin`, `Referer: /idols/`, `Accept: */*`.
  The Tag filter travels as an OkHttp request tag and is never sent as a header.
- **Network:** requests are limited to 1 per second. HTML/JSON pages are cached in memory for 5 minutes, so a
  refresh or a second chapter-list load sends no new request. A block page ("Sorry. Please try later") stops
  all requests for 5 minutes; no retry is sent, and the error shows the wait time.
- **Errors:** block page, HTTP error (with status code), changed page layout (selector finds nothing) and a
  real empty result each have their own message. An empty list is returned only for a real empty result
  (empty search JSON `[]`, feed past the last page, header-only creator). A block or HTTP error on page 2+
  fails the whole chapter list instead of returning a short list.
- **Request count (default settings):** browse = 1, refresh within 5 min = 0, search = 1, open manga =
  details 1 + chapter pages 2 (page 1 is the cached details page), repeat open = 0.

## Add the repo in Tachimanga (iPhone / iPad)

Tachimanga on iOS cannot install APKs. It loads extension files in the `.jar` format from the repo's
`index.pb` (or older `index.min.json`). The CI workflow builds the JAR from the APK with dex2jar and
publishes both formats.

1. In Tachimanga open **More → Extensions → Extension repos** (or **Browse → Extensions → settings →
   Extension Repos**) and add this URL:
   `https://raw.githubusercontent.com/godhak121605-afk/idolfap-extension/repo/index.pb`
2. Refresh the extensions list. Install **IdolFap**.
3. Enable NSFW sources in Tachimanga settings. The **IdolFap** source is now in Browse.

If `index.pb` fails to load, add the compatibility URL instead:
`https://raw.githubusercontent.com/godhak121605-afk/idolfap-extension/repo/index.min.json`

If `raw.githubusercontent.com` is slow or blocked on your network, use the jsDelivr mirror:
`https://cdn.jsdelivr.net/gh/godhak121605-afk/idolfap-extension@repo/index.pb`
(jsDelivr can cache for a few hours, so a new release can take time to show there.)

Manual JAR import: download `repo/idolfap-tachimanga-v1.0.4.jar` to the iPhone **Files** app, then in
Tachimanga open **Browse → Extensions → +** and select the file.

### If nothing shows on the iPhone

- **Extensions list stays empty:** open **Extension repos** and check the URL is saved and ends in
  `index.pb` or `index.min.json`. Then pull down on the Extensions list to refresh it.
- **Filter hides it:** turn off the language filter (or allow `all`) and turn on NSFW / 18+ content.
  The extension is marked NSFW, so Tachimanga hides it while NSFW is off.
- **Recent Tachimanga build:** update Tachimanga in the App Store (4.17 or newer is needed for
  extension lib 1.6; IdolFap uses 1.4, which older builds also read).
- **Extension installed, source list empty:** read the message shown in the source. A message that
  contains "Please try later" means the site blocked your network address. Stop the app for 5 minutes
  and use a different network (for example mobile data, not the same Wi-Fi as the computer).
- **JAR format:** the Tachimanga JAR holds only the extension classes (`eu/kanade/tachiyomi/extension/all/idolfap/`).
  The Kotlin runtime, OkHttp, Jsoup and the extension API come from Tachimanga, as in the official
  Keiyoushi JARs. The APK still holds the full Android build.

## Add the repo in Tachimanga (Android) / Mihon

1. Sideload `repo/idolfap-v1.0.4.apk` on the Android device, or host it and add a repo index.
2. In Tachimanga open **More → Extensions → Extension repos → Add repo**, or in Mihon open
   **Settings → Browse → Extension repos**.
3. Enter the URL of the index file, for example:
   `https://raw.githubusercontent.com/<owner>/<repo>/repo/index.min.json`
   (`repo/index.min.json` now points at the Tachimanga JAR, so Android apps should sideload the APK.)
4. Open the repo, install **IdolFap**, then enable NSFW sources.
5. The **IdolFap** source is now in Browse.

The files in `repo/` are built and signed with the Android debug key. Regenerate them after a build:

```bash
./tools/make_tachimanga_jar.sh repo/idolfap-v1.0.4.apk repo/idolfap-tachimanga-v1.0.4.jar
python3 tools/generate_repo.py
```

## Manual APK sideload (Android)

1. Build locally:

   ```bash
   export JAVA_HOME=/path/to/jdk-17
   export ANDROID_HOME=/path/to/android-sdk   # needs platforms;android-34 and build-tools;34.0.0
   ./gradlew assembleRelease
   ```

2. The APK is in `build/outputs/apk/release/`. Copy it to the phone as `idolfap-v1.0.4.apk`.
3. On the phone, allow installs from the file manager or browser, then open the APK.
   Tachimanga detects the `tachiyomi.extension` meta-data and the extension appears in **Extensions**.
4. Alternative from a computer: `adb install -r build/outputs/apk/release/*.apk`.

Release signing: without secrets, the release variant uses the debug signing config so it installs directly.
For a real keystore, add these repository secrets:

| Secret | Meaning |
| --- | --- |
| `KEYSTORE_BASE64` | base64 of the keystore file |
| `KEYSTORE_PASSWORD` | store password |
| `KEY_ALIAS` | key alias |
| `KEY_PASSWORD` | key password |

When `KEYSTORE_BASE64` exists, CI decodes it and passes `IDOLFAP_STORE_FILE`, `IDOLFAP_STORE_PASSWORD`, `IDOLFAP_KEY_ALIAS`, `IDOLFAP_KEY_PASSWORD` to Gradle, and `build.gradle.kts` signs the release build with that keystore.

## CI

`.github/workflows/build.yml` runs on `ubuntu-latest` with JDK 17:

1. Checkout, set up Java 17, set up Android SDK, `chmod +x gradlew`.
2. Optional keystore setup from secrets.
3. `./gradlew assembleRelease`.
4. Copy the APK to `repo/idolfap-v1.0.4.apk` and write `repo/index.min.json`.
5. Commit and push both files to the `repo` branch with `GITHUB_TOKEN`.

Publish trigger: push to `main` or manual **workflow_dispatch**.

## Build facts

- AGP 8.5.2, Kotlin 1.9.24, Gradle 8.7 wrapper, `compileSdk = 34`, `minSdk = 23`, JVM target 17.
- Dependencies are `compileOnly` because Mihon/Tachimanga provides them at runtime:
  `com.github.tachiyomiorg:extensions-lib:1.4.4`, `okhttp:5.0.0-alpha.11`, `okio:3.3.0`,
  `rxjava:1.3.8`, `jsoup:1.15.3`. The built APK contains only `IdolFap*` classes and the Kotlin stdlib;
  no OkHttp, Jsoup, RxJava or extensions-lib classes are packaged (checked with `dexdump`).
- JitPack has no `extensions-lib:1.4` artifact (its version list starts at 1.4.0 and ends at 1.4.4).
  This repo uses `1.4.4`, the latest 1.4.x build.
- `settings.gradle.kts` lists `google()`, `mavenCentral()`, `mavenLocal()`, then JitPack. `mavenLocal()` lets
  an offline build resolve `extensions-lib` from `~/.m2` when JitPack is unreachable; remove it if you do
  not want local Maven resolution.
- `gradle.properties` sets a 15 s HTTP connect timeout, a 30 s socket timeout and `preferIPv4Stack` to keep
  Gradle resolution stable on networks with broken IPv6.

## Search route

The `/idols/` search box is JavaScript. `searchIdols(str, cb)` lives in `/bundle/1798113334.js`:

```js
function searchIdols(str, callback) {
	$ajax('search', {search: str}, function(resp) {
		if (!Array.isArray(resp)) { resp = []; }
		callback(resp);
	}, '/search.php', false);
}
```

`$ajax(action, params, callback, apiroot)` does `xhr.open('POST', apiroot, true)`, sends `FormData`
with every key of `params`, then appends `action` and `json = true`. So the XHR is:

- Method: `POST`
- URL: `https://idolfap.com/search.php`
- Body: `search=<query>&action=search&json=true` (form URL-encoded)
- Response: JSON array of `{name, display_name, img, link, score}`

Verified with curl:

```bash
curl -sS -X POST https://idolfap.com/search.php \
  -F "search=winter" -F "action=search" -F "json=true"
# [{"name":"Winter","display_name":"Winter (Aespa)","img":"\/img\/winter.png","link":"\/idols\/winter\/","score":10000}]
```

Empty result verified: `search=zzzzzz` returns `[]`.

The extension posts the same form with `FormBody` (`IdolFap.searchMangaRequest`). An empty query does
not call `search.php`; it downloads `https://idolfap.com/idols/` and maps the A–Z list.

Search behavior:

- Query non-empty: `POST /search.php`. Each result becomes a manga with URL `/idols/<slug>/`.
- Query non-empty plus a Tag filter: each result becomes `/tag/<slug>/<tag>/` with title `ShortName: tag`
  from the JSON `name` field (for example search `winter` + `nude` -> `/tag/winter/nude/`, title `Winter: nude`;
  search `aespa` + `nude` -> `/tag/aespa/nude/`, details title `Aespa: nude` from `div.title`).
- Query empty: `GET /idols/`, all entries of the A–Z index. The Tag filter is ignored on the A–Z list
  because the site has no global tag page (`/tag/nude/` returns 404); tags exist only per idol.

## Model and behavior

- **Popular / Latest**: both read the front-page feed. Page 1 = `https://idolfap.com/`,
  page N = `https://idolfap.com/page/{n}/`. Each post is mapped to the first `/idols/` link in
  `div.post-categories`; results are deduplicated by idol URL.
- **Browse / search**: empty query = A–Z index (`/idols/`), query = `search.php`, Tag filter = per-idol/tag URL.
- **Filters**: a `Tag` select built from the tag vocabulary found in the idol dropdown, plus two
  header lines. The list matches the 23 non-`all` tags on `/idols/aespa/`.
- **Details**: `title` from `a.title` (idol page) or fallback `div.title` (tag page),
  `description` from `div.cat-body p.card-text`, `thumbnail_url` from `img.cat-image`,
  `genre` from `div.nav-gallery-tags a.dropdown-item` minus `all`, trimmed, deduped, max 40,
  `status = SManga.COMPLETED`.
- **Chapter list**: fetches page 1, reads the last page from `a[aria-label=Next]`, then fetches
  `.../page/{n}/` up to that number. Stops on a page with zero articles (returns what it has) or on a
  non-2xx page after page 1. Chapters are deduplicated by post URL. A safety cap of 2000 pages applies.
  The loop runs in both `fetchChapterList` (RxJava) and `getChapterList` (suspend) so Tachimanga and
  Mihon both use it.
- **Chapter names**: `{title}` from `div.post-details-left a`. Image posts add ` (N images)` when the
  listing shows a count (`5 <i class='icon-picture'></i>`). `chapter_number = 0f`.
  Dates use `data-date` with `SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)`; failures return `0L`.
- **Image post**: every `a.post-media-item[href]` under `/files/src/` in DOM order, first page index 0.
- **Video post**: exactly one page: the poster (`video.post-video[data-poster]`, fallback derived
  from the mp4 URL). The mp4 URL is derived at chapter-list time from the listing thumb hash
  (`/files/thumb/{id}-{hash}.jpg` -> `/files/src/{id}-{hash}.mp4`, verified on posts 171750, 171751,
  171752) and appended to the chapter name:
  `{title} (video) — Open in WebView: https://idolfap.com/files/src/{id}-{hash}.mp4`.
  `extensions-lib 1.4` has no `SChapter.description` field, so the chapter name is the only field
  that carries the URL and the WebView note. The page's `url` also holds the mp4 URL.
- **Mixed post**: if image anchors exist, they are returned. If no image anchors exist and a
  `video.post-video` exists, the poster is returned. The live site serves either images or one video,
  never both.
- **Headers**: desktop Chrome 131 UA, `Accept`, `Accept-Language: en-US,en;q=0.9`, `Referer: https://idolfap.com/`
  on all requests (covers image requests too). Rate limit 1 request/second via `rateLimit(1, 1, TimeUnit.SECONDS)`.
- **Paging guard**: page 1 of detail/chapter requests calls the base URL (`/`, `/idols/x/`, `/tag/x/y/`),
  later pages add `/page/{n}/`. Page 1 is requested once per chapter-list fetch.

## Verified selectors

All snippets below were fetched with a desktop Chrome UA on 2026-12-28 and checked with Jsoup 1.15.3
(the same parser the extension uses). Every selector is null-safe in `IdolFap.kt`; a missing element
returns `null`/empty and never throws.

### Feed listing item (`https://idolfap.com/`)

Selector: `article.post[data-id]`

```html
<article class='post' data-id='171752' data-alignment='false'>
    <div class="post-image-wrapper">
        <a href="/post/171752/">
            <div class="post-image">
                <img class="lazy" data-src="/files/thumb/171752-3a4913ca02fd4b39f8eb53ae43ed18e2.jpg" width="400" height="523" alt="Giselle - blowjob">
            </div>
        </a>
        <div class="post-categories">
            <a class='btn btn-tag btn-premium' href='/creator/SUNBOYZ/'>SUNBOYZ</a><a class="btn btn-tag" href="/idols/aespa/">Aespa</a><a class="btn btn-tag" href="/idols/giselle/">Giselle</a>
        </div>
        <div class="post-details post-details-animation">
            <div class='post-details-container'>
                <div class='post-details-left'>
                    <a href="/post/171752/">Giselle - blowjob</a>
                </div>
                <div class='post-details-right'>
                    <span class='post-details-set'>
                        <i class='icon-video'></i>
                    </span>
                </div>
            </div>
        </div>
    </div>
    <div class="post-footer">
        ...
        <div class='post-footer-left'>
            <div class="post-date" data-date="2026-12-28 09:58:37">December 28</div>
        </div>
    </div>
</article>
```

Image post (171744) shows the item count:

```html
<div class='post-details-right'>
    <span class='post-details-set'>
        5 <i class='icon-picture'></i>
    </span>
</div>
```

| Purpose | Selector | Verified result |
| --- | --- | --- |
| Post list | `article.post[data-id]` | 15 items on page 1; 15 on `/page/2/`; 0 on `/page/999999/` |
| Post id | `article.post[data-id]` attribute `data-id` | `171752` |
| Manga (idol) link | `div.post-categories a[href]` filtered by `startsWith("/idols/")` | `/idols/aespa/` |
| Post title | `div.post-details-left a` | `Giselle - blowjob` |
| Thumbnail | `img` attribute `data-src` (fallback `src`) | `/files/thumb/171752-3a4913ca02fd4b39f8eb53ae43ed18e2.jpg` |
| Video marker | `div.post-details-right i.icon-video` | present on 13 of 15 feed posts |
| Image count | `span.post-details-set` `ownText()` when not video | `5` for 171744 |
| Date | `div.post-date[data-date]` | `2026-12-28 09:58:37` |

Feed dedupe result: 15 posts map to 7 unique idols; the manga is the first `/idols/` link.

### Pagination (feed, idol page, tag page)

Selector: `div.page-pagination a[aria-label=Next]`, last page = trailing `/page/{n}/` number.

```html
<div class='page-pagination mt-3'>
    <ul class="pagination">
        <li class="page-item active"><a class="page-link" href="/page/1/">1</a></li>
        ...
        <li class="page-item">
            <a class="page-link" href="/page/8850/" aria-label="Next">
            <span aria-hidden="true" style="margin-inline-end: 2px;">&raquo;</span><span class="sr-only">Last</span>
            </a>
        </li>
    </ul>
</div>
```

- Feed page 1: `/page/8850/` -> last page 8850.
- Aespa page 1 and page 2: `/idols/aespa/page/883/` -> last page 883.
- Creator SUNBOYZ page 1 and page 2: `/creator/SUNBOYZ/page/221/` -> last page 221.
- The Next link points to the LAST page, not the next page. Page 2 is `/page/2/`, built by the extension.
- Page beyond the end (`/page/999999/`): 0 articles, no Next link -> `hasNextPage = false`, loop stops.
- With only one page there is no Next link -> last page defaults to 1.

### Idol A–Z index (`https://idolfap.com/idols/`)

Selector: `div.letter-section a[href]`, keep `href` starting with `/idols/`, reject paths with extra segments.

```html
<div class='letter-section' id='letter-A'>
    <h2 class='letter-title'><span>A</span></h2>
    <ul class='columns max-1-columns'>
        <li><a href='/idols/adya/'><b>ADYA</b></a></li>
        <li><a href='/idols/akmu/'><b>AKMU</b></a></li>
        ...
        <li><a href='/idols/aespa/'><b>Aespa</b></a></li>
        ...
```

Result: 759 unique idols. The search input itself is JS (`oninput="runSearch();"`,
`<input type="text" id='search' ...>`), so it is not scraped.

### Idol page (`https://idolfap.com/idols/aespa/`)

| Purpose | Selector | Verified result |
| --- | --- | --- |
| Name | `a.title` | `Aespa` |
| Description | `div.cat-body p.card-text` | `aespa (에스파; also stylized as æspa) is a four-member girl group under SM Entertainment. ...` |
| Cover | `img.cat-image` attribute `src` (fallback `img.cat-mini-image`) | `/img/aespa.png` -> `https://idolfap.com/img/aespa.png` |
| Tags | `div.nav-gallery-tags a.dropdown-item` | 24 links: `all` + 23 genres |

```html
<a class="title" href="/idols/aespa/">Aespa</a>
<div class="cat">
    <div>
        <img class='cat-image' src='/img/aespa.png'>
    </div>
    <div class="cat-body">
        <p class="card-text">aespa (에스파; also stylized as æspa) is a four-member girl group ...</p>
    </div>
</div>
<div class='nav-gallery-tags'>
    <div class="btn-group" style='padding: 0px;'>
        <a class="btn btn-lg btn-primary dropdown-toggle" href="#" data-toggle="dropdown">
        Tag: all            <i class="icon icon-angle-right"></i>
        </a>
        <div class="dropdown-menu">
            <a class="dropdown-item" href="/idols/aespa/">all</a>
            <a class="dropdown-item" href="/tag/aespa/softcore/">softcore</a>
            <a class="dropdown-item" href="/tag/aespa/nude/">nude</a>
            ...
```

Genres parsed (23, before the 40 cap): `softcore, nude, solo, fuck, anal, group, interracial,
bukkake, hardcore, public, idols, handjob, titjob, blowjob, footjob, av, tied, creampie, shemale,
lesbian, big, ahegao, premium`.

### Tag page (`https://idolfap.com/tag/aespa/nude/`)

Selector: `div.title` (a `.title` fallback when `a.title` is absent).

```html
<div class="mb-4">
    <div class="title" style="font-size:2em;letter-spacing: unset;padding-bottom: 0;">
        Aespa: nude        </div>
    <div class="subtitle">
        Nude body.        </div>
</div>
```

Listing articles on the tag page use the same `article.post[data-id]` markup and the same
`.../page/{n}/` pagination (`/tag/aespa/nude/page/2/`). `/tag/nude/`
(no idol) and `/tag/aespa/zzzz/` return 404, which is why the Tag filter maps onto idol-scoped tag URLs.

### Image post (`https://idolfap.com/post/171744/`)

| Purpose | Selector | Verified result |
| --- | --- | --- |
| Images | `a.post-media-item[href]` (href under `/files/src/`, not video) | 5 URLs, DOM order |
| Date | `div.post-date-inside[data-date-short]` | `2026-12-28 07:58:37` |
| Tags | `div.pb-block-tags a` | 6 links |
| Meta title | `meta[name=description]` attribute `content` | `Jennie - Backstage Fit. BLACKPINK, 김제니, 제니.` |

```html
<meta name='description' content='Jennie - Backstage Fit. BLACKPINK, 김제니, 제니.'>
...
<!-- IMAGE -->
<a class="post-media-item active" href="/files/src/171744-7f8577c700994df23bc1041a9111a1a8.jpg" target="_blank">
    <div class="spinner"></div>
    <img
            src="/files/src/171744-7f8577c700994df23bc1041a9111a1a8.jpg"
            alt="image"
            referrerpolicy="no-referrer"
            onload="this.classList.add('loaded'); this.previousElementSibling.style.display='none';"
    >
</a>
...
<div class="post-date-inside" data-date-short="2026-12-28 07:58:37">
    December 28            </div>
...
<div class='pb-block pb-block-tags'>
    <a class='btn btn-outline-tag btn-outline-border' href='/creator/Curated_404/'>Curated_404</a>
    <a class="btn btn-outline-tag m-1" href="/idols/blackpink/">BLACKPINK</a>
    <a class="btn btn-outline-tag m-1" href="/idols/jennie/">Jennie</a>
    ...
    <a class="btn btn-outline-tag m-1" href="/tag/jennie/softcore/">softcore</a>
</div>
```

Image URLs returned (in this order):

```text
https://idolfap.com/files/src/171744-7f8577c700994df23bc1041a9111a1a8.jpg
https://idolfap.com/files/src/171744-85c03ca6e7b8f3bc6730c5f6c1f1bc23.jpg
https://idolfap.com/files/src/171744-2707f054b8cd70aa575887f2eb70ebf8.jpg
https://idolfap.com/files/src/171744-b3c2740cd0656bf6d83a40a9acf40070.jpg
https://idolfap.com/files/src/171744-82fa3e2f863149af5f9ee992a012e838.jpg
```

### Video post (`https://idolfap.com/post/171752/`)

| Purpose | Selector | Verified result |
| --- | --- | --- |
| Video marker | `video.post-video` | present |
| Poster | `video.post-video` attribute `data-poster` | `/files/thumb/171752-3a4913ca02fd4b39f8eb53ae43ed18e2.jpg` |
| MP4 | `video.post-video source[src]` | `/files/src/171752-3a4913ca02fd4b39f8eb53ae43ed18e2.mp4` |
| Image anchors | `a.post-media-item[href]` | 0 on a video post |

```html
<div class="post-media">
    <!-- VIDEO -->
    <div class="post-media-item w-100 h-100">
        <video class="post-video" id="player-0"
                data-poster="/files/thumb/171752-3a4913ca02fd4b39f8eb53ae43ed18e2.jpg"
                playsinline
                controls
                muted
                preload="metadata"
                width=400                    height=523                    >
            <source
                    type="video/mp4"
                    src="/files/src/171752-3a4913ca02fd4b39f8eb53ae43ed18e2.mp4"
            />
        </video>
    </div>
</div>
```

Page list result for 171752: one page, `imageUrl = https://idolfap.com/files/thumb/171752-3a4913ca02fd4b39f8eb53ae43ed18e2.jpg`.
Chapter name: `Giselle - blowjob (video) — Open in WebView: https://idolfap.com/files/src/171752-3a4913ca02fd4b39f8eb53ae43ed18e2.mp4`.
The listing thumb hash equals the mp4 hash for posts 171750, 171751 and 171752.

## Repo layout

```text
settings.gradle.kts
build.gradle.kts                         # single-module Android application
gradle.properties
gradle/wrapper/gradle-wrapper.properties # + gradle-wrapper.jar, gradlew, gradlew.bat
src/main/AndroidManifest.xml
src/main/java/eu/kanade/tachiyomi/extension/all/idolfap/IdolFap.kt
src/main/java/eu/kanade/tachiyomi/extension/all/idolfap/IdolFapFactory.kt
.github/workflows/build.yml
repo/index.min.json
repo/idolfap-v1.0.4.apk                  # example debug-signed build of this tree
README.md
```

`PagingHelper.kt` is not included; pagination helpers live in `IdolFap.kt`.

## Verification performed

- `./gradlew assembleRelease` succeeds with JDK 17 and Android SDK platform 34 / build-tools 34.0.0.
  APK manifest checked with `aapt2 dump xmltree`: package, minSdk 23, targetSdk 34, INTERNET permission,
  `tachiyomi.extension.class = ...IdolFapFactory`, and the other five meta-data entries are present.
- The compiled `IdolFap.kt` was run on the JVM against the saved live HTML with real OkHttp 5, Jsoup 1.15.3,
  RxJava 1.3.8 and org.json, using thin stand-ins for the Mihon runtime classes and a fake HTTP interceptor.
  Checks that passed: factory creates one source with id `5571223948171201`; popular page 1 (7 idols,
  correct titles/thumbs, base URL requested once); latest page 2; A–Z (759 idols); `search.php` POST body
  and JSON parse; tag filter header and `/tag/winter/nude/` mapping; idol and tag details (title, description,
  cover, 23 genres, COMPLETED); chapter paging over 3 pages with a duplicated post (30 unique chapters,
  page 3 zero-article stop, each URL requested once, both RxJava and suspend paths); image post (5 pages in
  order); video post (1 poster page + mp4 URL); dead documents return null/empty without throwing.
- Not verified: installation and use inside Tachimanga or Mihon on a device/emulator, and the GitHub Actions
  workflow run itself (the same Gradle command and index generation were run locally).
