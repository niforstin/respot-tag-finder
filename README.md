<div align="center">

<img src="docs/images/icon.svg" width="96" height="96" alt="Tag Finder icon">

# Tag Finder

**Your Android phone can't find your Respot key finder? This free app can help.**

For Respot AP864097 tags (they show up as "iTAG"). No account, no ads.

[**⬇ Download for Android**](https://github.com/niforstin/respot-tag-finder/releases/download/v1.0.0/Tag-Finder-1.0.0.apk) · [Hilfe auf Deutsch](README.de.md) · [Full user guide](docs/user-guide.md)

Android 8 or newer · 0.5 MB · English and German

<img src="docs/images/scan.png" width="180" alt="Tag Finder lists a nearby tag while scanning">
<img src="docs/images/my-tags.png" width="180" alt="Saved tag with Ring and Protect buttons">
<img src="docs/images/protect.png" width="180" alt="Separation alert settings with 10, 20 or 45 seconds">
<img src="docs/images/map.png" width="180" alt="Last phone location on an OpenStreetMap map">

</div>

## Quick help

**What's wrong?** In our test on a Samsung Galaxy A26 (Android 16, December 2026), iSearching 1.1.3, the app named in the tag's manual, did not list the tags. Tag Finder searches in a different way and found them.

### Install it

1. On your phone, tap [**Download for Android**](https://github.com/niforstin/respot-tag-finder/releases/download/v1.0.0/Tag-Finder-1.0.0.apk) and open the file when it's done.
2. If Android blocks it, tap **Settings**, turn on **Allow from this source**, then go back.
3. Tap **Install**. Leave Google Play Protect on.

### Connect your tag

1. Hold the button on the tag for 3 seconds. **Two short beeps** mean it's on. One long beep means it's off, so hold it again.
2. Put the tag next to your phone and turn on Bluetooth.
3. Open Tag Finder, tap **Find a tag** and allow the permission it asks for.
4. Tap your tag, then **Test ring**. If it rings, give it a name and tap **Yes, save**.

From now on, tap **Ring** to find your keys.

### It doesn't work?

| Problem | Try this |
| --- | --- |
| No tag appears | Turn off Bluetooth on any other phone the tag was connected to, close other finder apps, then search again. |
| Still nothing | Update Android if you can. The special search needs a recent version of Android 16. On older versions, [use a code from a second phone](docs/user-guide.md#use-a-code-from-a-second-phone). |
| Samsung says the app is blocked | **Settings → Security and privacy → Auto Blocker**: turn it off, install, then turn it back on. |
| The tag doesn't beep at all | Replace the battery. |
| The map shows an old place | The tag has no GPS. The map shows where **your phone** was when it was last connected to the tag. |

Still stuck? See the [full user guide](docs/user-guide.md). There is no support.

> [!NOTE]
> Independent project, not affiliated with the makers or sellers of Respot or iSearching.

---

# For developers

[![CI](https://github.com/niforstin/respot-tag-finder/actions/workflows/ci.yml/badge.svg)](https://github.com/niforstin/respot-tag-finder/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/niforstin/respot-tag-finder)](https://github.com/niforstin/respot-tag-finder/releases/latest)
[![License: PolyForm Noncommercial](https://img.shields.io/badge/license-PolyForm%20Noncommercial-blue)](LICENSE.md)

Tag Finder is a native Android BLE client in plain Java. It has no third-party runtime dependencies and no Gradle, and the APK is under 500 KB.

## Why the tag is invisible

The tag sends a scannable advertisement containing service `FFE0`. Its name, `iTAG`, only arrives in a separate scan response. Android scans actively by default, so it asks for that response and can hold the result back until it arrives. On our test phone the response never reached the Bluetooth stack, so apps were told nothing.

Measured on a Samsung Galaxy A26 5G (SM-A266B, Android 16, API 36.1) with two AP864097 tags:

| Test | Result |
| --- | --- |
| iSearching 1.1.3, all permissions granted, 30 s | 0 of 2 tags listed |
| Bluetooth controller trace | 191 advertisements from the tags, 0 scan responses |
| Same test app, passive → active → passive, 20 s each | 2 → **0** → 2 tags found |
| Direct GATT connection to a known address | Worked for both tags |

So the fix is to not wait for the scan response:

```java
ScanSettings.Builder set = new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY);
if (passive()) set.setScanType(ScanSettings.SCAN_TYPE_PASSIVE); // API 36.1+
```

[`SCAN_TYPE_PASSIVE`](https://developer.android.com/reference/android/bluetooth/le/ScanSettings.Builder#setScanType(int)) delivers results "without waiting for scan responses". On older Android versions the app uses the standard scan. If that fails, a tag can be added by its address with a transfer code, because direct connections still work.

The full analysis, packet layout and GATT details are in [**docs/how-it-works.md**](docs/how-it-works.md).

## Features

- **Find and ring** tags, with a live signal strength check
- **Separation alerts** for up to four tags, after 10, 20 or 45 seconds, with automatic reconnection
- **Find my phone** by pressing the tag's button twice
- **Last location** of the phone while the tag was connected, on an in-app OpenStreetMap view (off by default)
- **Camera remote and voice memos** controlled by the tag's button
- **Transfer codes** to add a tag on a phone that can't discover it

## Project layout

| Path | What it does |
| --- | --- |
| [`src/Radio.java`](src/Radio.java) | Scanning and one-off ringing |
| [`src/Identity.java`](src/Identity.java) | Recognises a tag, encodes and decodes transfer codes |
| [`src/TagLink.java`](src/TagLink.java) | Serialised GATT client: alert, battery, button, RSSI |
| [`src/WatchService.java`](src/WatchService.java) | Foreground service that monitors up to four tags |
| [`src/WatchState.java`](src/WatchState.java) | Connection state machine, free of Android classes |
| [`src/PhoneFixes.java`](src/PhoneFixes.java), [`src/Place.java`](src/Place.java) | Opt-in phone location, one saved point per tag |
| [`src/MapPane.java`](src/MapPane.java), [`src/Tiles.java`](src/Tiles.java), [`src/Slippy.java`](src/Slippy.java) | Small OpenStreetMap viewer |
| [`src/FinderActivity.java`](src/FinderActivity.java), [`src/RemoteActivity.java`](src/RemoteActivity.java) | Screens, built in code |
| [`tests/`](tests) | JVM tests and 191 recorded advertisements with replaced addresses |

## Build and test

You need Linux or WSL, JDK 21, Python 3 and two Android SDK packages:

```bash
sdkmanager 'platforms;android-36.1' 'build-tools;35.0.0'

git clone https://github.com/niforstin/respot-tag-finder.git
cd respot-tag-finder
./tests/run.sh    # no SDK, phone or tag needed
./build.sh        # writes build/Tag-Finder-1.0.0-debug.apk
```

`build.sh` looks for the SDK in `ANDROID_HOME`, or in `~/Android/Sdk` if that isn't set. A debug build is signed with a different key, so uninstall the released app before installing one. That deletes your saved tags.

## Verify the download

The release is reproducible. If you build the `v1.0.0` tag with the tools above, every file in your APK is identical to the published one, apart from the signature in `META-INF`.

```bash
sha256sum Tag-Finder-1.0.0.apk
# f93db40623d1020b9992e0d8a868d8753a328059ae5e4a8f2b60cbcc4d00da8f

apksigner verify --print-certs Tag-Finder-1.0.0.apk
# Signer certificate SHA-256:
# 497601ea06b4adbab96153e8b3bfc6ec50c174a43e7fd730cc3780dad8ae5094
```

The package name is `cc.phase4.tagfinder`.

## Privacy and permissions

The app stores its data on the phone. There is no account, cloud sync, analytics or advertising.

| Permission | Why |
| --- | --- |
| Nearby devices | Find and connect to tags (Android 12 and newer) |
| Location | Android 8 to 11 require it for Bluetooth scanning. Otherwise only for the optional last location. |
| Notifications, foreground service | Separation alerts while the screen is off |
| Camera, microphone | Only when you open the camera remote or voice memos |
| Internet | Only when you open the map. OpenStreetMap then receives your IP address and the map area you view, which can be small when zoomed in. |

## Compatibility and limits

- **Tested on real hardware:** one phone (Samsung Galaxy A26 5G, Android 16) with two AP864097 tags. Android 16 was also tested in an emulator with simulated tags. On Android 8 and 11, emulators only covered installation, permissions and screens, not finding a tag.
- **Passive scanning needs API 36.1**, the later release of Android 16. Older versions depend on the standard scan, which may not find the tag.
- **Other iTAG-style tags** may work if they send the same advertisement, but none have been tested.
- The tag has no GPS, and nobody else's phone helps to find it. Ringing only works within Bluetooth range.
- Power saving can delay alerts. Monitoring must be restarted after a reboot or after Bluetooth was off.

## Project status

Complete and not actively developed. No support. See [building your own version](CONTRIBUTING.md) and [security](SECURITY.md).

## License

© 2026 Nicolas Forstinger. Free to use, noncommercial sharing only. [LICENSE.md](LICENSE.md) applies.

Fonts: [Inter](assets/inter-OFL.txt) and [Lora](assets/lora-OFL.txt), SIL Open Font License. Map data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright).

[Impressum](https://forstinger.business/impressum/)
