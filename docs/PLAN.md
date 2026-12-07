# KDrive Gallery — Plan

## Goal

A fast, pleasant Android photo/video gallery for media stored in Infomaniak kDrive, with an iPhone Photos-inspired look and feel.

## Product principles

- **Gallery first, file manager second.** The primary view is photos, not folders.
- **Fast by default.** Aggressive thumbnail caching, prefetching, and local indexing.
- **Private.** No analytics, no third-party trackers. Data stays between the device and Infomaniak.
- **Native Android.** Kotlin + Jetpack Compose, Material 3 foundations with iOS-inspired layout choices where they improve the photo experience.

## MVP (v0.1)

1. **Connect**
   - Paste a personal Infomaniak API token with the `drive` scope.
   - Auto-discover accessible drives (`GET /2/drive/init?with=drives`); no drive ID entry.
   - Default the gallery root to the top-level `Photos` directory (case-insensitive).
   - Folder picker in settings to choose another directory.
   - OAuth2 is not usable for kDrive data: Infomaniak only grants the `drive` scope to
     personal tokens and explicitly authorised OAuth clients.

2. **Photos tab**
   - Timeline grid grouped by day/month.
   - Thumbnails loaded from kDrive `/thumbnail` endpoint.
   - Recursive scan of the selected folder and all sub-folders (`depth=unlimited`).
   - Pull to refresh / incremental sync.
   - Tap to open viewer.

3. **Viewer**
   - Full-screen image/video.
   - Swipe between items.
   - Pinch to zoom, double-tap.
   - Video playback (Media3).
   - Favorite action.

4. **Albums tab**
   - Recents, Favorites, Videos (virtual albums).
   - Folder-backed albums (mapped from kDrive folders).

5. **Search tab**
   - Filename search (API-backed initially).
   - Later: local index for instant search.

6. **Local cache**
   - Room index for media metadata.
   - Disk cache for thumbnails/previews.
   - Offline browsing of previously seen items.

## v0.2+

- Multi-select, share sheet, download to device.
- Album management (create/edit kDrive folders/albums).
- EXIF date/GPS extraction and timeline based on "taken at".
- People/places (on-device only, optional).
- Memories/highlights.
- Background sync and new-photo notifications.
- Widget.
- HEIC/Live Photo polish.

## Architecture

```
app/
  ui/           Compose screens + navigation + theme
  domain/       use cases / app state
  data/
    api/        Retrofit/kotlinx.serialization kDrive API client
    auth/       OAuth/token storage
    repository/ Media repository (remote + local)
    db/         Room cache (planned)
```

**Data flow:** kDrive API -> Repository -> Room index/cache -> ViewModel -> Compose UI.

## Key kDrive API endpoints (initial)

- `GET /2/drive/init?with=drives` — list accessible drives
- `GET /3/drive/{driveId}/files/{folderId}/files` — list folder contents (cursor pagination)
  - add `depth=unlimited` to list the whole subtree; not allowed on root folder `1`
- `GET /3/drive/{driveId}/files/{fileId}` — file metadata
- `GET /2/drive/{driveId}/files/{fileId}/thumbnail` — thumbnail
- `GET /2/drive/{driveId}/files/{fileId}/preview` — preview
- `GET /2/drive/{driveId}/files/{fileId}/download` — original download

Auth: `Authorization: Bearer <personal API token>`. The `drive` scope is not available to ordinary
third-party OAuth applications; see the README for details and references.

## Risks / decisions

- **Licensing:** This project is GPL-3.0. The official Infomaniak Android app is also GPL-3.0; reuse/reference is compatible, but keep attribution clear.
- **Thumbnails:** Use kDrive thumbnails for grid; preview/original for viewer. Cache aggressively.
- **Timeline correctness:** Prefer EXIF capture date when available; fall back to file timestamps.
- **Large libraries:** Paginate API calls and index locally; never block UI on full-drive scans.
  Recursive listings use `depth=unlimited` to keep the request count low; 429 responses are retried.
- **Auth UX:** Infomaniak restricts the `drive` scope to personal tokens/authorised OAuth clients, so
  token onboarding (with automatic drive/folder discovery) is the practical default.

## Milestones

- [x] M1: Project scaffold
- [x] M2: Token login + automatic drive/folder selection
- [x] M3: Real photo grid from kDrive folder
- [x] M4: Full-screen viewer + video playback
- [x] M5: Local Room cache + offline mode (basic)
- [x] M6: Albums/favorites/search (basic)
- [ ] M7: Release-ready hardening (errors, empty states, tests, CI)
- [ ] M8: Background sync / notifications
- [ ] M9: Favorites sync to server
