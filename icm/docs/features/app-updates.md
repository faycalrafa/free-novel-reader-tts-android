# App updates

## What it does

Checks GitHub for a newer release at start and on request, downloads the APK, verifies that it is signed with the
same key, and opens Android's installer. The changelog screen lists what changed.

## How it works

1. `ReaderViewModel` calls `checkForUpdate(silent = true)` at start. The About screen calls it with
   `silent = false`, which also reports "up to date" and errors.
2. `AppUpdateManager.checkForUpdate` reads the list of releases and takes the first one, the newest.
   Pre-releases are in that list, so a published beta is offered to users of the stable version too.
3. `isNewerVersion` compares versions as in semantic versioning:

   | Installed | Release | Offered |
   |---|---|---|
   | `5.0.0-beta.1` | `v4.9.0` | No |
   | `5.0.0-beta.1` | `v5.0.0-beta.2` | Yes |
   | `5.0.0-beta.9` | `v5.0.0-beta.10` | Yes |
   | `5.0.0-beta.1` | `v5.0.0` | Yes |
   | `5.0.0` | `v5.0.0-beta.2` | No |

4. `downloadApk` saves to `cacheDir/updates/update-latest.apk` and reports progress. The Phonon Voices download
   uses it with another file name, see [`phonon-voices.md`](phonon-voices.md).
5. `checkSignatureCompatibility` compares certificate fingerprints. If they differ, a dialog explains that Android
   will refuse the update unless the app is removed first.
6. If installs from this app are not allowed yet, the matching system screen opens. Otherwise the installer does.

The user can also save the APK to a folder of choice.

## Key files

| File | Job |
|---|---|
| `data/updater/AppUpdateManager.kt` | Check, compare, download, verify, install |
| `ui/reader/delegate/ReaderAppUpdateDelegate.kt` | Steps and state |
| `UpdateDialogs.kt`, `ui/reader/components/UpdateDialogs.kt` | Dialogs |
| `ui/about/AboutScreen.kt` | Manual check |
| `ui/about/ChangelogScreen.kt` | `FullReleaseHistory` |
| `res/xml/file_paths.xml` | Lets the installer read the file |

## Settings and stored data

Only the downloaded APK in the cache; it is deleted before the next download. There is no switch for the check at
start. The request sends no user data, only a fixed app name as user agent.

## Invariants

- Version and `versionCode` are changed in all places listed in
  [`icm/_rules/11-stack-adapters.md`](../../_rules/11-stack-adapters.md), and the code goes up by one each time.
- Debug and release builds are signed with the same permanent key. A new key would lock out every user.
- The first asset that ends in `.apk` and does not start with `phonon` is used. Versions up to 5.1.0 take the
  first APK of any name, so the engine APK is uploaded after BookReader's.
- Android does not install a lower `versionCode` over a higher one. Going back from a beta means uninstalling.
- If a fingerprint cannot be read, the update goes on and Android's own check decides.

## Tests

`data/updater/AppUpdateManagerTest.kt`: version order, reading a release, the engine APK being skipped,
fingerprint format.

## How to extend

- **A new release:** put an entry at the top of `FullReleaseHistory`; the first entry gets the "Latest" mark.
  Write the release text in `.github/workflows/release.yml`. For a beta keep `prerelease: true` there, for a
  stable version set it to `false`.
- **Offer betas only to beta users:** read the `prerelease` field in `parseReleaseJson`, and choose the first
  release that fits the installed version instead of the first in the list.
