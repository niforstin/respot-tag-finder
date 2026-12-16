# How it works

Why some Android phones can't see Respot AP864097 tags, how we measured it, and how Tag Finder talks to them.

- [The discovery problem](#the-discovery-problem)
- [Measurements](#measurements)
- [What Tag Finder does](#what-tag-finder-does)
- [Recognising a tag](#recognising-a-tag)
- [GATT services](#gatt-services)
- [Transfer codes](#transfer-codes)
- [Monitoring](#monitoring)
- [Reproduce it yourself](#reproduce-it-yourself)

## The discovery problem

The tag sends a legacy, connectable and scannable advertisement (`ADV_IND`). It contains the service UUID `FFE0` and a manufacturer field, but not the name. The name `iTAG` is only in the scan response (`SCAN_RSP`), which a scanner has to ask for.

Android scans actively by default. It sends that request and can wait for the response before it reports the device to apps ([AOSP source](https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android16-release/system/gd/hci/le_scanning_reassembler.cc)). If the response never arrives, the app may hear nothing at all, not even about the advertisement that was received correctly.

```mermaid
sequenceDiagram
    participant Tag
    participant Phone as Phone Bluetooth stack
    participant App
    Note over Tag,App: Active scan, Android's default
    Tag->>Phone: Advertisement (FFE0, manufacturer data)
    Phone--xTag: Asks for the scan response
    Note over Phone: No response seen, result held back
    Phone--xApp: Nothing
    Note over Tag,App: Passive scan, Tag Finder on API 36.1+
    Tag->>Phone: Advertisement (FFE0, manufacturer data)
    Phone->>App: Result delivered immediately
```

## Measurements

Taken on 15 December 2026 with two AP864097 tags and a Samsung Galaxy A26 5G (SM-A266B, Android 16, API 36.1).

| Test | Result |
| --- | --- |
| iSearching 1.1.3 (`com.lenzetech.antilost`), Bluetooth, nearby devices and location allowed | Empty list after 30 s |
| nRF Connect 4.29.1 with filters cleared | Neither tag listed |
| Samsung controller trace | 77 and 114 advertisements from the two tags, no matching scan responses |
| Two unrelated devices during active scanning | 161 and 126 scan responses, so active scanning itself worked |
| Linux laptop (BlueZ, Intel AX210), 15 s | 8 advertisements **and** 7 scan responses with the name `iTAG` |
| Same test app on the Samsung, 20 s per run | Passive: 2 of 2. Active: 0 of 2. Passive again: 2 of 2 |
| Direct GATT connection on the Samsung | Both tags connected and rang |

The test app used the same code in all three runs and no stored addresses. Only the scan type changed, and that alone made the tags disappear and reappear.

**What this doesn't show.** The trace records what the phone's Bluetooth controller passed on, not what was on the air. It can't tell whether the tag answered too late, the request was missed, or the controller filtered the response. We tested one phone model and two tags, so this says nothing about failure rates on other phones or in other batches.

## What Tag Finder does

1. **API 36.1 and newer:** scans with [`SCAN_TYPE_PASSIVE`](https://developer.android.com/reference/android/bluetooth/le/ScanSettings.Builder#setScanType(int)), so every advertisement is reported without waiting for a scan response.
2. **Older versions:** the public API has no passive option, so it uses the standard scan. This works on phones that do receive the response.
3. **If scanning fails:** you can enter a [transfer code](#transfer-codes). Tag Finder then connects straight to that address without scanning.

A search runs for up to 20 seconds in the foreground. See [`Radio.java`](../src/Radio.java).

## Recognising a tag

`FFE0` is used by many unrelated devices, so the app never relies on it alone. A result counts as a tag only if **all** of these are true ([`Identity.java`](../src/Identity.java)):

- it is connectable
- it advertises service `FFE0`
- it has manufacturer data for company ID `0x0105`
- the first six bytes of that data equal the device's own Bluetooth address

Example, with a replaced address:

```text
02 01 06                                      Flags: LE only, general discoverable
03 02 E0 FF                                   16-bit service UUID: FFE0
0E FF 05 01 C2 00 00 00 00 7A 66 02 01 03 00  Manufacturer data, company 0x0105
            └─── address ───┘ └─ not decoded ─┘
```

The name isn't checked, because it may never arrive.

## GATT services

| Service | Characteristic | Use |
| --- | --- | --- |
| `1802` Immediate Alert | `2A06` Alert Level | Write `2` to ring, `0` to stop. Tag Finder stops after about 1.8 s. |
| `180F` Battery | `2A19` Battery Level | Read, 0 to 100 % |
| `FFE0` Vendor | `FFE1` | Notifies when the button is pressed |

`FFE0` also has `FFE2` to `FFE7`. Their purpose is unknown and the app never touches them.

Before ringing, the app checks that `1802/2A06` and `FFE0/FFE1` exist. Android's GATT client can only handle one operation at a time, so [`TagLink.java`](../src/TagLink.java) runs them one after the other, each with a timeout. Monitoring and ringing share one connection, so they never compete for the tag.

## Transfer codes

A code looks like `C200-0000-007A-A9`. It is the Bluetooth address plus a CRC-8 checksum that catches typos.

It is **not** a password. Anyone who has the code can make that tag ring while it's nearby and not connected to another phone, so treat it as private.

## Monitoring

[`WatchService`](../src/WatchService.java) is a foreground service that holds up to four connections. The decisions are made in [`WatchState`](../src/WatchState.java), which has no Android dependencies and is tested on a plain JVM.

```mermaid
stateDiagram-v2
    [*] --> Starting
    Starting --> Connected: first connection
    Starting --> Stopped: no connection in 50 s
    Connected --> Checking: connection drops
    Checking --> Connected: back in time, no alert
    Checking --> Missing: 10, 20 or 45 s pass, alert
    Missing --> Connected: tag returns
    Connected --> Stopped: user stops
```

While a tag is missing, reconnection attempts slow down from a few seconds to at most once a minute. A short wake lock covers the waiting time so that the alert also works with the screen off.

If **Save last location** is on, the service keeps one recent phone position per tag and freezes it when the connection drops. Old cached positions are never used, and there is no location history.

## Reproduce it yourself

1. Turn off Bluetooth on every other phone the tag has been connected to. A tag that is already connected may not show up.
2. Run an active and a passive scan of the same length on the same phone, changing nothing but the scan type. Passive scanning needs API 36.1.
3. Compare with a second scanner, such as `bluetoothctl scan le` on Linux.

If you publish your results, leave out full Bluetooth addresses, transfer codes and complete Android bug reports, because they can contain private data.
