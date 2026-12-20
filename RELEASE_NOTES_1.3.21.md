# Sonveil 1.3.21

## Fixed

- Restored Home shelves, Favorites, Artist pages, album lists, and related artwork loading for OpenSubsonic/Navidrome servers that return `releaseDate` and `originalReleaseDate` as `{year, month, day}` objects. This fixes the remaining decoding failure introduced by the 1.3.19 album model changes.

## Notes

- 1.3.21 supersedes 1.3.19 and 1.3.20. Install `Sonveil-1.3.21.apk` over 1.3.20; the signing certificate is unchanged.
- Includes unified album grouping, the persistent library index, artwork fallbacks, and flexible decoding for numeric `musicFolderId` values from 1.3.20.

## Validation

- Album grouping, repository, model, and OpenSubsonic date/folder decoding tests: 34 pass.
- Built and signed by GitHub Actions; `apksigner verify` passed in the release workflow.
