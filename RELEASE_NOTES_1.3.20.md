# Sonveil 1.3.20

## Fixed

- Restored Home shelves, Favorites, Artist pages, album lists, and related artwork loading for servers that return numeric `musicFolderId` values. This fixes the regression introduced in 1.3.19 when the new album index began decoding that field.

## Notes

- 1.3.20 supersedes 1.3.19. Install `Sonveil-1.3.20.apk` over 1.3.19; the signing certificate is unchanged.
- This release includes the unified album grouping, persistent library index, and artwork fallback changes from 1.3.19.

## Validation

- Album grouping, repository, model, and music-folder ID decoding tests: 33 pass.
- Built and signed by GitHub Actions; `apksigner verify` passed in the release workflow.
