# Brivio

**Siap berangkat. Nggak ada yang ketinggalan.**

Brivio is a smart packing checklist: you pick an activity, check off what you bring, and after a few sessions it learns which items you actually use (frequency score + Apriori) and suggests them next time.

Pre-thesis project, Computer Science, BINUS University Semarang.

## Files

| File | Description |
| --- | --- |
| `Brivio-v0.4.apk` | Android app, version 0.4 (Android 8.0+) |
| `Outline Pre-Thesis Brivio.pdf` | Pre-thesis outline (exported from the latest Google Doc) |
| `source/` | Source code, version 0.4 (see below) |

## Install the APK

1. Download `Brivio-v0.4.apk` on your Android phone.
2. Open it and allow **Install unknown apps** if asked.
3. Already have an older Brivio? Install over it, your data is kept.

## Source code

| Folder | Platform | Tech | Status |
| --- | --- | --- | --- |
| [`source/android`](source/android) | Android | Kotlin, Jetpack Compose, Room | Released (the APK above) |
| [`source/web`](source/web) | Browser, iPhone and Android | HTML, CSS, JavaScript (PWA) | Live at brivio-app.netlify.app |
| [`source/ios`](source/ios) | iOS 17+ | SwiftUI | Not compiled yet |

All three run the same recommendation logic (frequency score + Apriori) and keep the data on the device. The release signing key is not included, so a release build made from this repo is signed with a debug key.

## Links

- Website: https://brivio.netlify.app
- Web app: https://brivio-app.netlify.app
- Instagram: [@brivio.go](https://www.instagram.com/brivio.go)
