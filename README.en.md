<p align="center"><img src="docs/images/banner.svg" alt="JMComicCu" width="560"></p>

# JMComicCu

English | [简体中文](README.md)

> This project is for adults only. If you are under 18, do not download, build, install or use it.

JMComicCu is a third-party Android comic client. The interface is built on [ZeroUI](https://github.com/Xocio/ZeroUI), so every page can switch between a Miuix look and a Material 3 look. Protocol, networking and image handling come from the `core` module of [JMComicX](https://github.com/Sakura-TWT/JMComicX).

JMComicCu is not affiliated with, endorsed by or authorized by JMComic or its operators. The repository does not provide or store any comics; everything the app shows comes from third-party services the user chooses to access.

## About this project

This project reinvents the wheel. Excellent projects such as [JMComicX](https://github.com/Sakura-TWT/JMComicX) and [jmcomic-miuix](https://github.com/137458/jmcomic-miuix) already exist. I first meant to improve them, but did not want to open pull requests and depend on others, so I rewrote one for my own use on top of [ZeroUI](https://github.com/Xocio/ZeroUI), with those two repositories as references, and released it under GPL-3.0.

Feel free to pick whichever project suits you best. Thank you!

## Features

- Home: a feed recommended from your taste (taste data stays on the device); double-tap the title to return to the top.
- Categories: rankings (weekly, monthly), weekly picks, serials, latest, featured, random, hot tags, creators, novels and articles.
- Search: title, tag, author or album number, search history, hot tags and rankings.
- Details: cover, authors, tags, description, comments, chapter list and related albums.
- Reader: vertical scrolling, paged reading in either direction and landscape spreads, scrambled page restoration, zoom, preloading, auto scroll and auto page turn.
- Account: sign in, register, password recovery, check-in, tasks and titles, favorites, tag favorites and cloud reading history.
- Bookshelf: local groups with new chapter alerts and a home screen widget.
- Downloads: offline downloads, export to a folder or zip, optional Wi-Fi only.
- Appearance: Miuix and Material 3 styles, a Liquid Glass bottom bar, top bar blur, custom colors and tablet layouts.
- Other: Simplified Chinese, English and Russian interfaces, backup and restore, in-app updates.

## Modules

```text
:app  ──▶  :kit   UI framework (ZeroUI)
  │
  └────▶  :core  protocol, networking, lines, session, image restoration (pure Kotlin, from JMComicX)
```

| Module | Contents |
| --- | --- |
| `:core` | API routes, tokens, response decryption, dynamic domains and line selection, cookie session, chapter templates, scrambled image restoration |
| `:kit` | ZeroUI design system: theme, components, navigation, motion, Liquid Glass |
| `:app` | Pages and state: `comic` (repository, image requests, paging) and `feature/*` (home, rankings, search, details, reader, me, settings) |
| `:baselineprofile` | Generates the Baseline Profile and measures cold start |

## Requirements

- JDK 21
- Android SDK 37 (platform 37.2)
- Runs on Android 8.0 (API 26) and above

## Common commands

```bash
./gradlew :app:assembleDebug
./gradlew :core:test testDebugUnitTest lintDebug
bash tools/ci.sh
```

The live tests in `core` are skipped unless the environment variable `JMX_LIVE=1` is set.

## Credits

- [Sakura-TWT/JMComicX](https://github.com/Sakura-TWT/JMComicX): the original project of the `core` module and the image restoration.
- [137458/jmcomic-miuix](https://github.com/137458/jmcomic-miuix): reference for features and interaction.
- [HapeLee/JMComicX](https://github.com/HapeLee/JMComicX): a fork of JMComicX that the `core` module was taken from.
- [Xocio/ZeroUI](https://github.com/Xocio/ZeroUI): the UI framework.
- [compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix), Jetpack Compose, OkHttp, Coil and other open source projects.

Licenses of third-party code and dependencies are listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

## License

[GPL-3.0](LICENSE)

## Disclaimer

This project is for technical research and learning only and offers no commercial service. Users are responsible for checking local laws, platform rules and account terms, and for their own sign-in, content access and caching. All comics, images, text and related content belong to their original authors and rights holders.
