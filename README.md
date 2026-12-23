<p align="center"><img src="img/card.png" alt="Ferrylane: Android to iPhone. Just scan and save." width="100%"></p>

<p align="center">
<a href="https://github.com/nanumanojbhat/Ferrylane/releases/latest/download/Ferrylane.apk"><img alt="Download the APK" src="https://img.shields.io/badge/Download-APK-5b5bd6?style=for-the-badge&logo=android&logoColor=white"></a>
<a href="https://nanumanojbhat.github.io/Ferrylane/"><img alt="Website" src="https://img.shields.io/badge/Visit-website-8f5bd6?style=for-the-badge&logo=githubpages&logoColor=white"></a>
</p>

<p align="center">
<a href="https://github.com/nanumanojbhat/Ferrylane/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/nanumanojbhat/Ferrylane/total?label=downloads&color=34a853"></a>
<a href="https://github.com/nanumanojbhat/Ferrylane/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/nanumanojbhat/Ferrylane?color=5b5bd6"></a>
<a href="https://github.com/nanumanojbhat/Ferrylane/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/nanumanojbhat/Ferrylane?color=f5b400"></a>
<a href="https://github.com/nanumanojbhat/Ferrylane/forks"><img alt="Forks" src="https://img.shields.io/github/forks/nanumanojbhat/Ferrylane"></a>
<a href="https://github.com/nanumanojbhat/Ferrylane/issues"><img alt="Open issues" src="https://img.shields.io/github/issues/nanumanojbhat/Ferrylane"></a>
<a href="https://github.com/nanumanojbhat/Ferrylane/commits/main"><img alt="Last commit" src="https://img.shields.io/github/last-commit/nanumanojbhat/Ferrylane"></a>
<img alt="Android 15 or newer" src="https://img.shields.io/badge/Android-15%2B-34a853">
<a href="LICENSE"><img alt="MIT licence" src="https://img.shields.io/badge/licence-MIT-8f5bd6"></a>
</p>

Send photos, videos and files from an Android phone to an iPhone or computer over Wi-Fi or the phone's hotspot. Nothing to install on the other side.

<p align="center">
<img src="img/home.webp" width="30%" alt="Selected files with size and type breakdown">
<img src="img/sent.webp" width="30%" alt="Files delivered, with the scan code">
<img src="img/files.webp" width="30%" alt="Gallery of selected files">
</p>

## What it does

| | |
|---|---|
| **No internet needed** | Files go straight across your own network |
| **No app on the other side** | The iPhone camera and browser are enough |
| **Big files** | Streamed, and interrupted downloads can resume |
| **Both directions** | Receive files and text back into Downloads/Ferrylane |
| **Motion photos** | Play the motion on the iPhone and save it as a video |
| **Contacts and events** | Contact and calendar files open straight into the iPhone |
| **Room mode** | Everyone who scans can add and get files, with big screen, hearts, collage and keepsake |
| **Hotspot guide** | Two steps, asks for 5 GHz on Android 16 and newer, falls back on its own |
| **Link check** | The iPhone page measures the speed and suggests the hotspot when it is slow |
| **Private** | No account, no ads, no tracking |

## How it works

```mermaid
sequenceDiagram
    participant A as Android phone
    participant B as iPhone or computer
    A->>A: Pick files, tap Send
    A-->>B: Scan the code on your own network
    B->>A: Open the page
    A->>B: Download the files
    B->>A: Send files or text back
```

## Build

Needs a JDK (17 or newer), `zip`, `openssl` and a folder holding `aapt2`, `android.jar` (API 37), `r8.jar`, `apksig.jar` and `zxing.jar` (ZXing core 3.5.4).

```
TC=/path/to/tools bash build.sh
```

The APK is written to `out/Ferrylane.apk`. The first build creates your own signing key next to the project folder.

## Contribute

Ideas, bug reports and pull requests are welcome. See [CONTRIBUTING](CONTRIBUTING.md).

[Terms, privacy and licences](https://nanumanojbhat.github.io/Ferrylane/legal.html)

## Support the project

If Ferrylane is useful to you, give it a star, share it with a friend, or [suggest an idea](https://github.com/nanumanojbhat/Ferrylane/issues/new/choose). See the [changelog](CHANGELOG.md).

## Licence

MIT, see [LICENSE](LICENSE). Uses ZXing (Apache 2.0), see [THIRD-PARTY.txt](THIRD-PARTY.txt).

Crafted by Manoj Bhat.
