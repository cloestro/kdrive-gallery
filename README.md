# KDrive Gallery

An Android photo and video gallery for [Infomaniak kDrive](https://www.infomaniak.com/en/ksuite/kdrive), inspired by the look and feel of Apple Photos.

> Status: working MVP. Connect with an Infomaniak API token; the app discovers your drive, selects the top-level `Photos` folder, and indexes every photo and video below it recursively.

## Why

Infomaniak kDrive is a solid Swiss cloud storage offer, but its Android app is primarily a file manager. This project aims to provide a dedicated gallery experience for photos and videos stored in kDrive:

- timeline photo grid (day/month grouping, exactly three square thumbnails per row)
- iPhone-style Years / Months / All browsing bar and top type filters
- full-screen viewer: horizontal swiping, filmstrip, pinch/double-tap zoom
- swipe-up photo info: exact date, device, lens, exposure, resolution, and an OpenStreetMap map
- video playback
- albums and favorites
- fast local cache for large libraries
- private, no trackers

## Features (planned)

| Feature | Status |
|---|---|
| Photos timeline grid (day grouping) | Implemented |
| 3-column square thumbnail grid | Implemented |
| Years / Months / All browsing bar | Implemented |
| Type filters (All / Photos / Videos / Favorites) | Implemented |
| Full-screen viewer with horizontal swiping | Implemented |
| Filmstrip of neighbouring photos | Implemented |
| Pinch / double-tap zoom | Implemented |
| Photo info sheet with EXIF (device, lens, exposure) | Implemented |
| Map of where a photo was taken (OpenStreetMap) | Implemented |
| Custom adaptive launcher icon | Implemented |
| Albums (Recents/Favorites/Videos) | Implemented |
| Search (local indexed filenames) | Implemented |
| Video playback (Media3, authenticated) | Implemented |
| kDrive API client (list/thumbnail/preview/download) | Implemented |
| Connect via personal API token | Implemented |
| Automatic drive discovery (no drive ID needed) | Implemented |
| Default top-level `Photos` folder (case-insensitive) | Implemented |
| Recursive sync of all sub-folders | Implemented (`depth=unlimited`) |
| Folder picker in settings | Implemented |
| Room cache / offline index | Implemented |
| Quick incremental sync (`last_modified`) | Implemented |
| Deletions in kDrive (trash) pruned on quick sync | Implemented |
| OAuth2 login (PKCE/AppAuth) | Not available for kDrive data — see below |
| Favorites toggle sync to server | TODO |
| Background full sync | Implemented (WorkManager) |

See [docs/PLAN.md](docs/PLAN.md) for the roadmap.

## Tech stack

- **Kotlin** + **Jetpack Compose** (Material 3)
- **Navigation Compose**
- **Retrofit** + **OkHttp** + **kotlinx.serialization** for the Infomaniak kDrive API
- **Coil 3** for image loading
- **Media3** for video playback
- **Room** for the local index, **WorkManager** for background sync and EXIF scanning
- Min SDK 26, target SDK 35

## Project structure

```text
app/src/main/java/com/cloestro/kdrivegallery/
  MainActivity.kt
  KDriveGalleryApp.kt
  ui/
    navigation/      # bottom tabs: Photos / Albums / Search
    theme/           # iOS-inspired neutral palette
    photos/          # timeline grid
    albums/          # album grid
    search/          # search UI
    settings/        # connect + folder picker
    viewer/          # swipable viewer, filmstrip, info sheet, OSM map
  data/
    api/             # kDrive REST API interface + models
    auth/            # encrypted token + selection storage
    metadata/        # range-download + EXIF parsing
    repository/      # recursive sync, drive/folder discovery
    model/           # UI/domain media model
  domain/            # app state
```

## kDrive API

This app uses the Infomaniak kDrive REST API:

- API docs: https://developer.infomaniak.com/
- Base URL: `https://api.infomaniak.com/`
- Auth: `Authorization: Bearer <token>`

Endpoints used:

- `GET /2/drive/init?with=drives` — list the drives accessible to the token
- `GET /3/drive/{driveId}/files/{folderId}/files` — list files (cursor pagination: `limit`, `cursor`)
  - `depth=unlimited` returns the whole subtree recursively (not allowed on root folder `1`)
- `GET /3/drive/{driveId}/files/{fileId}` — file metadata
- `GET /3/drive/{driveId}/trash` — trashed items (used to prune locally cached deletions)
- `GET /3/drive/{driveId}/trash/{fileId}/files` — children of a trashed folder
- `GET /2/drive/{driveId}/files/{fileId}/thumbnail` — thumbnail
- `GET /2/drive/{driveId}/files/{fileId}/preview` — preview
- `GET /2/drive/{driveId}/files/{fileId}/download` — original file

kDrive's JSON API does not expose EXIF. For the info sheet, the app sends a `Range: bytes=0-3145727`
request to the download endpoint, parses the first 3 MB with AndroidX `ExifInterface`, and discards
the temporary file. This keeps metadata cheap and avoids downloading originals. The map uses raster
tiles from OpenStreetMap and therefore needs no API key; tiles are attributed in the UI.

### Onboarding

1. The user pastes a personal API token with the `drive` scope.
2. The app calls `/2/drive/init?with=drives` and picks a usable drive.
3. It looks for a directory named `Photos` (case-insensitive) directly below the drive root.
4. If found, that folder becomes the gallery root. Otherwise the drive root is used.
5. The selected folder is scanned recursively and indexed in Room.
6. Settings → **Choose another folder** lets the user pick any other directory.

The token is stored with `EncryptedSharedPreferences`. No drive ID or folder ID has to be typed.

## Why not OAuth2?

Infomaniak's OAuth2/OIDC endpoint (`https://login.infomaniak.com/authorize`) is available, but the
kDrive API scope (`drive`) is not granted to ordinary third-party OAuth applications: they receive
identity scopes such as `openid`, `profile`, `email`, and `phone`. The `drive` scope is available to
personal API tokens ("Application par défaut") and to OAuth clients that Infomaniak has explicitly
authorised (for example, rclone registers its own client ID).

Consequences for this app:

- A normal “Sign in with Infomaniak” button would authenticate the user but could not list or read
  kDrive files, so it would be misleading.
- The reliable, self-service path is a personal API token with the `drive` scope.
- If Infomaniak grants an authorised OAuth client ID for this project, an Authorization Code + PKCE
  flow can be added later without changing the data layer.

References:

- <https://developer.infomaniak.com/getting-started>
- <https://www.infomaniak.com/en/support/faq/2567/add-and-manage-infomaniak-api-applications>
- <https://github.com/sstolz/kdrive-mcp-server/issues/99> (OAuth app tokens only offer OpenID scopes)
- <https://github.com/rclone/rclone/blob/master/backend/kdrive/kdrive.go> (authorised client ID and `drive` scope)

## Development

### Prerequisites

- JDK 17+ (JDK 21 works)
- Android SDK 35 (`platforms;android-35`, `build-tools;35.0.0`)
- Gradle 8.9+ (a wrapper is not committed; `gradle assembleDebug` works)

You do not need Android Studio to build the APK.

### Build

```bash
export ANDROID_HOME="$HOME/android-sdk"
export JAVA_HOME=/path/to/jdk-21
gradle assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

To build a signed release APK, create `keystore.properties` in the repository root (it is gitignored):

```properties
storeFile=keystore/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

Then run:

```bash
gradle assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`.

**Keep `keystore/release.jks` and `keystore.properties` backed up.** The release signing key is
required to install updates over an existing release build; if it is lost, the app must be
uninstalled (and local data cleared) before a new signing key can be used.

To install an APK on a connected phone:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

Never commit API tokens, client secrets, or signing keys. Tokens entered in the app are stored only
on the device (in encrypted shared preferences).

## Contributing

Contributions are welcome. Please open an issue before large changes so the UX and architecture stay coherent.

Guidelines:
- keep the gallery fast (grid performance matters more than features)
- keep privacy-first defaults (no trackers, no third-party analytics)
- prefer small, reviewable PRs

## License

This project is licensed under the **GNU General Public License v3.0** (GPL-3.0). See [LICENSE](LICENSE).

Copyright (C) 2026 cloestro

This project is an independent client and is not affiliated with Infomaniak. "Infomaniak" and "kDrive" are trademarks of Infomaniak.
