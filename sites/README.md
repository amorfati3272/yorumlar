# Yorumlar — Declarative Site Configs (`sites/`)

This directory is the **single source of truth** for supported streaming and community comment sites in **Yorumlar** (`github.com/amorfati3272/yorumlar`).

- The Android build packages `sites/` directly into APK assets as bundled defaults.
- When users run **Sync from GitHub** (no login required), the app downloads `sites/index.json` and each entry's JSON file from `sites/sites/<siteId>.json` or `sites/community/<siteId>.json` directly from `https://raw.githubusercontent.com/amorfati3272/yorumlar/main/sites/`.
- Domain changes pushed to `main` (e.g., `activeDomain` / `candidateDomains`) and HTML selector improvements are merged into users' local targets while preserving their toggle preferences.

## Folder Layout

```text
sites/
├── README.md
├── index.json               # Catalog manifest listing every site config
├── sites/                   # Streaming sites (sourceGroup: STREAMING)
│   ├── yabancidizi.json
│   ├── hdfilmcehennemi.json
│   ├── dizibox.json
│   └── ...
└── community/               # Community & review sites (sourceGroup: COMMUNITY)
    ├── letterboxd.json
    ├── imdb.json
    ├── eksisozluk.json
    └── ...
```

## Contributing a Domain Update or Selector Fix

1. Edit the matching file in `sites/sites/<siteId>.json` (for streaming sites) or `sites/community/<siteId>.json` (for community/review sites), or create a new `<siteId>.json` and add it to `sites/index.json`.
2. Keep `siteId` lowercase alphanumeric (`[a-z0-9_-]`), matching the filename.
3. Update `activeDomain` (without `https://`) and keep older mirrors inside `candidateDomains`.
4. Increment `configVersion` by `1` so clients detect the update cleanly.

### Supported Fields

| Field | Description | Example |
|---|---|---|
| `siteId` | Unique lowercase ID matching filename | `"yabancidizi"` |
| `name` | Display title shown in the app | `"YabancıDizi"` |
| `sourceGroup` | `"STREAMING"` or `"COMMUNITY"` | `"STREAMING"` |
| `categories` | Tags for filtering | `["Dizi", "Yabancı"]` |
| `activeDomain` | Primary live domain (no scheme) | `"yabancidizi.news"` |
| `candidateDomains` | Fallback/mirror domains | `["yabancidizi.news", "yabancidizi.io"]` |
| `protectionType` | `"CLOUDFLARE"` or `"NONE"` | `"CLOUDFLARE"` |
| `defaultEnabled` | Enabled by default on first install | `true` |
| `fetchMode` | `"STATIC_HTML"`, `"WEBVIEW_CLICK_AND_SCROLL"`, `"AJAX_GET"`, `"AJAX_POST"`, `"WP_REST"`, `"DISQUS"` | `"WEBVIEW_CLICK_AND_SCROLL"` |
| `searchMethod` | `"GET"` or `"POST"` | `"GET"` |
| `searchPathTemplate` | Path template using `{query}` | `"/arama?q={query}"` |
| `searchFormParam` | Form key when `searchMethod` is `"POST"` | `"q"` |
| `resultLinkSelector` | CSS selector scoping title links on search pages | `".poster a[href], .serie-item a[href]"` |
| `episodeLinkSelector` | CSS selector scoping episode links on show pages | `".episodes-list a[href], .bolumler a[href]"` |
| `clickBeforeParseSelector` | Optional button/tab selector clicked by WebView before reading comments | `".show-comments, #load-comments"` |
| `ajaxUrlTemplate` | Optional comment endpoint (`{domain}`, `{postId}`) | `"https://{domain}/wp-admin/admin-ajax.php?action=comments&id={postId}"` |
| `ajaxPostIdRegex` | Regex capturing `postId` from page HTML | `"data-post-id=[\"'](\\d+)"` |
| `commentItemSelector` | CSS selector for each comment container | `".comment-item, .yorum-satir"` |
| `authorSelector` | CSS selector inside item for username | `".comment-author, .author-name"` |
| `bodySelector` | CSS selector inside item for comment text | `".comment-text, .yorum-metin"` |
| `dateSelector` | CSS selector inside item for timestamp | `"time, .comment-date"` |
| `dateAttr` | Attribute on `dateSelector` (blank = element text) | `"datetime"` |
| `likesSelector` | CSS selector inside item for likes/votes | `".likes-count, [data-like-count]"` |
| `likesAttr` | Attribute on `likesSelector` (blank = element text) | `"data-count"` |
| `ratingSelector` | CSS selector inside item for user score | `".rating, [itemprop=ratingValue]"` |
| `spoilerSelector` | CSS selector inside item marking spoilers | `".spoiler-warning, .contains-spoilers"` |
| `nextPageSelector` | CSS selector for next comment page link | `"#comments a.next, .pagination a.next"` |
| `stripSelectors` | Child selectors stripped from item before reading body | `[".comment-actions", ".reply-btn"]` |
| `minCommentLength` | Minimum cleaned character length (default `12`) | `12` |
| `configVersion` | Integer revision bumped on edits | `1` |
| `notes` | Notes for contributors/maintainers | `"Primary Turkish series portal"` |
