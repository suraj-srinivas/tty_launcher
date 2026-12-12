# Changelog

## 1.0.0 — 2026-12-09

- First open-source release.
- Native Android launcher with a text-only favourites drawer and alphabetical
  app drawer.
- Pad navigation, auto-repeat, wrapping, live search and keyboard-clearance
  lift.
- Six presets: green, amber, DOS, Solarized, Ubuntu and Paper. Solarized is the
  default; all presets share JetBrains Mono metrics.
- All visible labels, dates and alphabetical headers are lower case.
- Green, amber, DOS and Ubuntu use muted, low-saturation palettes. Every preset
  keeps the terminal card darker than the page.
- Keycaps use a subtle 8-bit bevel with rounded corners; the terminal card is
  recessed with a matching inset bevel. Buttons have no outlines or outer
  shadows, and the apps-screen keys match the home keys at 62×60 dp. Enter is a
  solid accent key with a page-coloured glyph in every preset (ink on paper).
  All labels are lower case. The apps search box is 64 dp with 17 sp text in
  every preset. The app menu is a short, headerless terminal-style strip opened
  by the circled-`i` info key: `>` on the selected row in bold accent, no row
  fill, and the same 16 sp / 1.6 line spacing as the card. On home the info key
  sits above the camera and offers reorder, uninstall and app info; on apps it
  sits above the settings key and offers uninstall and app info. The info key
  toggles the strip, Back also closes it, and a slim inverted title bar attached
  above it reads `press ⓘ button again to close`.
  The pad is up/enter/down; horizontal swipes switch pages. On the apps screen
  the arrows sit under the search box and the settings key is bottom-right. On
  home the four buttons form `up`/`down` then `enter`/info with a 24 dp gutter,
  centred against the card; on apps the info key sits 6 dp above settings. Long-pressing anywhere no longer opens
  settings; use the screen-2 settings key.
- Optional generated lock-screen wallpaper.
- Favourites editor, settings sheet and system Home-app shortcut.
- No internet permission, ads, analytics or accounts.
