# Security

Please report vulnerabilities privately through [**Report a vulnerability**](https://github.com/niforstin/respot-tag-finder/security/advisories/new). Include the app version, the Android version and the steps to reproduce it.

Tag Finder is not actively developed, so a fix can't be promised.

## Download safely

- Only download the APK from [this repository's releases](https://github.com/niforstin/respot-tag-finder/releases).
- Keep Google Play Protect turned on.
- [Compare the checksum and signing certificate](README.md#verify-the-download) if you want to be sure the file is genuine.

## Known limits by design

- A transfer code contains the tag's Bluetooth address. It isn't a password, but anyone who has it can ring that tag when it's nearby and not connected.
- The tags have no pairing or authentication. That's how the hardware works, and the app can't change it.
