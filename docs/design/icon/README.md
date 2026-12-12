# The app icon

**In use (6.0.1, owner 2026-12-12): the sun and moon pin.** A map pin split into day (orange) and night (navy), its head half
a sun and half a moon, on the paper colour. `app/src/main/res/drawable/ic_launcher_foreground.xml` and `_monochrome.xml`,
`icon_bg` #ECEBE7, `mipmap-xxxhdpi/ic_launcher.png` (Android 7 and 7.1) and `store/icon.png`. Source: `sun-and-moon.svg`.

**Kept in case the owner changes their mind: the pin is a window** (`window/`). A dusk sky inside a map pin, the sun half set on
the horizon, its light on the water. To use it: copy `window/ic_launcher_foreground.xml` and `window/ic_launcher_monochrome.xml`
over the two in `app/src/main/res/drawable/`, render `window/window.svg` (viewBox cropped to 18 18 72 72, rounded 22%) to
`mipmap-xxxhdpi/ic_launcher.png` (192 px) and `store/icon.png` (256 px), bump the version.

The sheets the owner chose from: `first-three-2026-12-12.png` (sun on the tower, the sun pin, the cover) and
`pins-2026-12-12.png` (the sun pin, the window, sun and moon).
