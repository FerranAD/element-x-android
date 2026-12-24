[![Latest build](https://github.com/FerranAD/element-x-android/actions/workflows/build.yml/badge.svg?query=branch%3Adevelop)](https://github.com/FerranAD/element-x-android/actions/workflows/build.yml?query=branch%3Adevelop)
[![Element X Android Matrix room #element-x-android:matrix.org](https://img.shields.io/matrix/element-x-android:matrix.org.svg?label=%23element-x-android:matrix.org&logo=matrix&server_fqdn=matrix.org)](https://matrix.to/#/#element-x-android:matrix.org)
[![Localazy](https://img.shields.io/endpoint?url=https%3A%2F%2Fconnect.localazy.com%2Fstatus%2Felement%2Fdata%3Fcontent%3Dall%26title%3Dlocalazy%26logo%3Dtrue)](https://localazy.com/p/element)

# Element X Enhanced

[Download the signed ARM64 APK](https://github.com/FerranAD/element-x-android/releases/latest/download/element-x-enhanced-arm64.apk) · [Install with Obtainium](#install-with-obtainium)

Open **Add emoji** in a conversation to find **Emoji**, **Stickers** and **GIF**. You can choose a GIF from your phone immediately.
For online search, [configure an HTTPS GIF catalogue](docs/gif-support.md#set-up-an-online-catalogue). See [sticker packs](docs/sticker-interoperability.md)
and [pinned and low-priority chats](docs/chat-organisation.md) for the other fork features.

Element X Enhanced is an unofficial fork of [Element X Android](https://github.com/element-hq/element-x-android), the Android [Matrix](https://matrix.org/) client developed by [Element](https://element.io/). The fork uses its own Android application ID and launcher icon. See [Android identity and service configuration](docs/android-identity.md).

Compared to the previous-generation [Element Classic](https://github.com/element-hq/element-android), the application is a total rewrite, using the [Matrix Rust SDK](https://github.com/matrix-org/matrix-rust-sdk) underneath and targeting devices running Android 7+. The UI layer is written using [Jetpack Compose](https://developer.android.com/jetpack/compose), and the navigation is managed using [Appyx](https://github.com/bumble-tech/appyx).

The official Element X app is available on [Google Play](https://play.google.com/store/apps/details?id=io.element.android.x) and [F-Droid](https://f-droid.org/packages/io.element.android.x).

## Install with Obtainium

This release supports ARM64 Android devices. Open [Add to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.github.ferranad.elementx%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2FFerranAD%2Felement-x-android%22%2C%22author%22%3A%22FerranAD%22%2C%22name%22%3A%22Element%20X%20Enhanced%22%2C%22additionalSettings%22%3A%7B%22includePrereleases%22%3Afalse%2C%22includeDrafts%22%3Afalse%2C%22filterReleaseTitlesByRegEx%22%3A%22%5EElement%20X%20Enhanced%20%5B0-9%5D%7B2%7D%5C%5C.%5B0-9%5D%7B2%7D%5C%5C.%5B0-9%5D%2B%24%22%2C%22apkFilterRegEx%22%3A%22%5Eelement-x-enhanced-arm64%5C%5C.apk%24%22%2C%22versionExtractionRegEx%22%3A%22%5B0-9%5D%7B2%7D%5C%5C.%5B0-9%5D%7B2%7D%5C%5C.%5B0-9%5D%2B%24%22%7D%7D) on Android and confirm the import. The [import configuration](docs/obtainium.json) tracks stable releases for `com.github.ferranad.elementx` and selects the ARM64 APK.

To add it manually, open Obtainium’s **Add App** screen and enter `https://github.com/FerranAD/element-x-android`. Leave prereleases and drafts disabled. Filter release titles with `^Element X Enhanced [0-9]{2}\.[0-9]{2}\.[0-9]+$`, filter APKs with `^element-x-enhanced-arm64\.apk$`, and set **Trim version string with RegEx** to `[0-9]{2}\.[0-9]{2}\.[0-9]+$`.

Before installing, compare the signing certificate SHA-256 shown in Obtainium with `4b600a7efb007465a71131ed7de7755218db4f3866c75f357d866751422d85ff`. The release also includes this fingerprint in `signing-certificate-sha256.txt`. Enable background update checks in Obtainium’s settings if you want automatic alerts. [Obtainium documentation](https://wiki.obtainium.imranr.dev/app_tracking/)

## Table of contents

<!--- TOC -->

* [Install with Obtainium](#install-with-obtainium)
* [Screenshots](#screenshots)
* [Translations](#translations)
* [Rust SDK](#rust-sdk)
* [Status](#status)
* [Minimum SDK version](#minimum-sdk-version)
* [Contributing](#contributing)
* [Build instructions](#build-instructions)
* [Support](#support)
* [Copyright and License](#copyright-and-license)

<!--- END -->

## Screenshots

These screenshots show upstream Element X Android.

<!--
Commands run before taking the screenshots:
adb shell settings put system time_12_24 24
adb shell am broadcast -a com.android.systemui.demo -e command enter
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 1337
adb shell am broadcast -a com.android.systemui.demo -e command network -e mobile show -e level 4
adb shell am broadcast -a com.android.systemui.demo -e command network -e wifi show -e level 4
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false
adb shell am broadcast -a com.android.systemui.demo -e command battery -e plugged false -e level 100

And to exit demo mode:
adb shell am broadcast -a com.android.systemui.demo -e command exit
-->

|<img src="./docs/images-lfs/screen_1_light.png" width="280" />|<img src="./docs/images-lfs/screen_2_light.png" width="280" />|<img src="./docs/images-lfs/screen_3_light.png" width="280" />|<img src="./docs/images-lfs/screen_4_light.png" width="280" />|
|-|-|-|-|
|<img src="./docs/images-lfs/screen_1_dark.png" width="280" />|<img src="./docs/images-lfs/screen_2_dark.png" width="280" />|<img src="./docs/images-lfs/screen_3_dark.png" width="280" />|<img src="./docs/images-lfs/screen_4_dark.png" width="280" />|

## Translations

Element X Android supports many languages. You can help us to translate the app in your language by joining our [Localazy project](https://localazy.com/p/element). You can also help us to improve the existing translations.

Note that for now, we keep control on the French and German translations.

Translations can be checked screen per screen using our tool Element X Android Gallery, available at https://element-hq.github.io/element-x-android/. Note that this page is updated every Tuesday.

More instructions about translating the application can be found at [CONTRIBUTING.md](CONTRIBUTING.md#strings).

## Rust SDK

Element X leverages the [Matrix Rust SDK](https://github.com/matrix-org/matrix-rust-sdk) through an FFI layer that the final client can directly import and use.

We're doing this as a way to share code between platforms and while we've seen promising results it's still in the experimental stage and bound to change.

## Status

The fork includes pinned favourites, collapsible low-priority chats, and an independent Android package. Native GIFs, sticker packs, and production distribution are still in development. See the [validation report](docs/fork-validation.md) for tested behaviour.

## Minimum SDK version

Element X Android requires a minimum SDK version of 24 (Android 7.0, Nougat). We aim to support devices running Android 7.0 and above, which covers a wide range of devices still in use today.

Element Android Enterprise requires a minimum SDK version of 33 (Android 13, Tiramisu). For Element Enterprise, we support only devices that still receive security updates, which means devices running Android 13 and above. Android does not have a documented support policy, but some information can be found at [https://endoflife.date/android](https://endoflife.date/android).

## Contributing

Want to get actively involved in the project? You're more than welcome! A good way to start is to check the issues that are labelled with the [good first issue](https://github.com/element-hq/element-x-android/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22) label. Let us know by commenting the issue that you're starting working on it.

But first make sure to read our [contribution guide](CONTRIBUTING.md) first.

You can also come chat with the community in the Matrix [room](https://matrix.to/#/#element-x-android:matrix.org) dedicated to the project.

## Build instructions

Use JDK 21, Android SDK Platform 37, and Build Tools 36.0.0 and 37.0.0. Run `git lfs pull` after cloning, then build the F-Droid development APK with the checked-in wrapper.

```sh
./gradlew :app:assembleFdroidDebug
```

For synchronised favourite order, install the patched SDK AAR and enable the matching Gradle property. The SDK guide covers emulator and ARM64 builds. See the [Android build guide](docs/android-baseline.md), [patched SDK guide](patches/matrix-rust-sdk/README.md), and [upstream maintenance guide](docs/upstream-maintenance.md).

## Support

Report fork-specific issues in the [fork's GitHub issue tracker](https://github.com/FerranAD/element-x-android/issues). For upstream Element X questions, see the [upstream issue tracker](https://github.com/element-hq/element-x-android/issues) and [Matrix room](https://matrix.to/#/#element-x-android:matrix.org).

## Copyright and License

Copyright (c) 2025 Element Creations Ltd.
Copyright (c) 2022 - 2025 New Vector Ltd.

This software is dual licensed by Element Creations Ltd (Element). It can be used either:

(1) for free under the terms of the GNU Affero General Public License (as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version); OR

(2) under the terms of a paid-for Element Commercial License agreement between you and Element (the terms of which may vary depending on what you and Element have agreed to).

Unless required by applicable law or agreed to in writing, software distributed under the Licenses is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the Licenses for the specific language governing permissions and limitations under the Licenses.
