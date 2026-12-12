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
  every preset. Long-pressing `enter` opens an in-window menu navigated with the
  arrow keys: a one-tap uninstall (the system still asks to confirm) and app
  info, plus `reorder` on the home screen, which moves the selected favourite
  with the arrows and confirms on `enter`, with a faint instruction line
  floating above the card. The menu is a short, headerless terminal-style strip:
  `>` on the selected row in bold accent, no row fill, and the same 16 sp / 1.6
  line spacing as the card. All four pad keys share one 12 dp gap on both
  screens; the fourth is a circled-`i` info key that toggles the app menu (Back also
  closes it), with a faint close hint above the menu, and the
  enter long-press is gone. On the apps screen the pad sits under the search
  box and the launcher-settings key is bottom-right. Horizontal swipes switch
  pages.
- Optional generated lock-screen wallpaper.
- Favourites editor, settings sheet and system Home-app shortcut.
- No internet permission, ads, analytics or accounts.
