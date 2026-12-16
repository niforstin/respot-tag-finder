# Building your own version

Tag Finder is not actively developed, and contributions are not accepted. You can build your own version under the [license](LICENSE.md):

- Change the application ID in `brand.json`, so that it doesn't clash with the official app.
- Change the `AGENT` contact in `src/Tiles.java` and follow OpenStreetMap's [tile usage policy](https://operations.osmfoundation.org/policies/tiles/).
- Run `./tests/run.sh` and `./build.sh`, then test with a real tag.

## Release checklist for the official app

1. Raise `version` and `code` in `brand.json`, and update `CHANGELOG.md`.
2. Build with the release key: `TAG_SIGNING_DIR=/path/to/keys ./build.sh`. The certificate must match the one in the README, or existing users can't update.
3. Test the exact APK file on a real phone with a real tag.
4. Tag the commit, create the GitHub release, and attach the APK and `SHA256SUMS`.
5. Update the download links and checksum in `README.md` and `README.de.md`.
