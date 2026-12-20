# Sonveil 1.3.19

Unified albums, persistent library index, and artwork fallback improvements.

## What's new

- **Unified album grouping:** split albums (for example deluxe editions or duplicate server entries) now appear as one album across Albums, Artists, Home, Search, Favorites, and Android Auto. Opening a group merges and deduplicates its tracks by server song ID.
- **Persistent album index:** Sonveil remembers the library album index between sessions and refreshes it in the background after sign-in, sweeping each music folder separately. Grouping works across pages instead of only within the current list.
- **Better album artwork:** artwork falls back through album, grouped-member, and track cover IDs before lazily requesting same-origin `getAlbumInfo2` images. Android Auto album tiles use the same album-art fallback path.

## Fixed

- Albums from different music folders are no longer merged; grouped albums remain isolated per folder and respect differing artist IDs.
- Refresh operations no longer inflate grouped song counts or durations, and screens refresh when a background library index finishes.
- Album-info artwork caching is account-scoped, empty failures are retried, and an empty sweep no longer clears a populated index.
- Metadata and artwork fixes, including decoded artist biographies, better popular-track filtering, artist portrait fallbacks, and collection-scoped download progress.

## Validation

- 32 album grouping, repository, and model tests pass.
- Built and signed by GitHub Actions; `apksigner verify` passed in the release workflow.
