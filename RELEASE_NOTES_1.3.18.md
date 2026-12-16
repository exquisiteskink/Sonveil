# Sonveil 1.3.18

Signing certificate rotation. No functional changes.

## Important

- Sonveil 1.3.18 is signed with a new release certificate. Android will not install it over an earlier release.
- Uninstall the old Sonveil app, then install `Sonveil-1.3.18.apk`. App data and downloads stored by the old install are removed with the uninstall; re-add your server and sign in again.
- Future updates will install normally over 1.3.18.

Validation: built and signed by GitHub Actions; `apksigner verify` passed in the release workflow.
