# Architecture

English | [简体中文](ARCHITECTURE.md)

## Modules

```text
:app  ──▶  :kit  ──▶  Miuix / Material 3 / Compose
  └────▶  :core ──▶  OkHttp / kotlinx
```

Shared components go in `:kit`. Components that belong to one feature go in that feature's package in `:app`.

## `:kit` packages

| Package | Contents |
| --- | --- |
| `theme` | `ZeroTheme`, `ThemeSettings`, semantic colors and typography |
| `components` | Text, buttons, cards, list rows, inputs, windows, pages, icons and drag reordering |
| `navigation` | `ZeroNavHost`, `page`, `pushUnique`, `DeferUntilSettled` |
| `motion` | Transitions and reduced motion |
| `glass` | Blur, Liquid Glass controls, HyperOS 4 glass (`OverlayHost`, navigation bar and rail) and page backgrounds |
| `effect` | Flowing background and ripple shaders |

## `:app` packages

| Package | Contents |
| --- | --- |
| `core` | `AppContainer`, `appViewModel` and the symbol icon cache |
| `data` | Settings model and storage, share codes, background image, update check, language and logs |
| `navigation` | `AppRoute` |
| `feature/welcome` | Welcome flow |
| `feature/main` | Main frame and bottom bar |
| `comic` | `ComicRepository`, cover and reader image requests, scrambled page decoder, paging |
| `feature/comic` | Shared covers, comic grid and state messages |
| `feature/home` | Home page with promoted groups and its thumbnail preview |
| `feature/discover` | Rankings |
| `feature/search` | Search |
| `feature/detail` | Album details |
| `feature/reader` | Reader |
| `feature/mine` | Me tab |
| `feature/settings` | App settings, theme settings, bottom bar settings, background settings and the about page |
| `feature/update` | Update dialog |

## Theme

`ZeroTheme` takes one `ThemeSettings` and hands down colors, typography, scale, motion and appearance options.

## Components

Components dispatch on the active style inside `:kit`:

- `Card`: a card. The caller sets the inner padding.
- `ListCard` / `ListSection`: groups of settings rows.
- `CardSlice`: a grouped row for lazy lists.
- `ButtonVariant.Primary` / `Secondary`: button emphasis.
- `ZeroPage` / `ZeroPageFrame`: the standard page with a collapsing top bar and blur.

With the HyperOS 4 glass selected, the top bar, dialogs, bottom sheets, dropdown menus, tab rows and the buttons, cards and text fields inside windows switch to the glass components. Dialogs, sheets and menus sample the screen recorded by `OverlayHost`, which wraps the app root.

## Pages and state

- Pages that load data use a `ViewModel` and an immutable `UiState`. See `HomeViewModel`.
- Dependencies are created in `AppContainer`. Pages get their ViewModel through `appViewModel { ... }`.
- UI state such as typed text or dialog visibility uses `rememberSaveable`.
- Flows that need confirmation can use `ConfirmDialogState.confirm()`.

## Navigation

Routes are declared in `AppRoute` and need `@Serializable`:

```kotlin
@Serializable
data class AlbumDetail(val albumId: String) : AppRoute
```

Register the page in `AppNavGraph` in `AppRoot.kt` and navigate with `controller.pushUnique(route)`.

Heavy content can be wrapped in `DeferUntilSettled`, which composes it after the enter transition ends.

## Settings

`SettingsRepository` stores `AppSettings`. Settings pages read and write through `LocalAppController`. To add a setting:

1. Add a field to `AppSettings` or `AppearanceExtras`.
2. If it affects the theme, pass it to `ThemeSettings` in `toThemeSettings`.
3. Add the row to a settings page.

## Welcome flow

- `WelcomeViewModel` runs the checks and tracks completion.
- `SetupChecks` defines the app's own check items.
- `WelcomeScreen` handles paging, permission requests and page composition.
- `WelcomeFx` holds the hero visual and the page motion.

`SetupItemId.required` decides whether an item blocks the next step.

## Tests

| Test | Covers |
| --- | --- |
| `SettingsCodecTest` | Settings encoding and decoding, tolerance of bad input, reset to defaults |
| `SettingsRepositoryTest` | State publishing and persistence |
| `AppRouteTest` | Route serialization and de-duplication |
| `WelcomeViewModelTest` | Check flow and reachable pages |
| `StringResourcesTest` | Keys and placeholders across the three languages |
| `SlicePositionTest` | Grouped row positions |
