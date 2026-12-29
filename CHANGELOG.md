# Changelog

Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/); versions follow
[Semantic Versioning](https://semver.org/spec/v2.0.0.html). Until 1.0.0 the public API — the surface
recorded in [`underlay/api/underlay.api`](underlay/api/underlay.api) — may change in any minor
version.

## [Unreleased]

## [0.11.0] - 2026-12-29

### Added

- `dispersion` on `UnderlayEdge` and `ViewUnderlay.setEdge`: red, green and blue refract by different
  amounts, so the edge gets a colored fringe where light meets dark.
- `border` on `Modifier.blurredUnderlay` and `setBorder` on `ViewUnderlay`: a light border along the
  outline of the underlay. API 29+.

### Changed

- `Modifier.blurredUnderlay` takes `border` after `edge`, and the constructor of `UnderlayEdge` takes
  `dispersion`: rebuild against this version, and name the arguments that follow `edge`.

## [0.10.1] - 2026-12-28

### Fixed

- On API 31+ a `Snapshot` of a still host trembled, by up to a few pixels, while the radius changed,
  as with `progress` under a dragged sheet, or while the overlay moved.
- On API 31+ a live `Snapshot` turned pale at the weak end of a gesture: the window background shone
  through the host, which looked like a flash.
- On API 31+ a live `Snapshot` with a radius under about 3 px was not blurred.
- A `refresh()` on every frame froze the `Snapshot` until the calls stopped.
- An overlay with `liveSnapshot` dismissed from an `OnDrawListener` of the host crashed the app.
- A cutout under a rotated overlay also uncovered the part of the element that the host clips.

## [0.10.0] - 2026-12-28

### Added

- `saturation` on `Modifier.blurredUnderlay` and `ViewUnderlay`: makes the host in a `Snapshot` more
  or less colorful, so a photo keeps its color under a light tint. `SystemBlur` ignores it.
- `edge` on `Modifier.blurredUnderlay` and `setEdge` on `ViewUnderlay`: the host refracts along the
  edge of the underlay, as through the rim of a glass. API 33+; there an underlay with an edge uses
  `Snapshot`.
- `onLuminanceChange` on `Modifier.blurredUnderlay` and `ViewUnderlay`: tells how bright the backdrop
  is with its tint, to pick a text color that reads over it.

### Changed

- `Modifier.blurredUnderlay` takes `saturation` and `edge` after `noise`, and `onLuminanceChange`
  before `onSourceChange`: rebuild against this version, and name the arguments that follow them.
- `:sample` has a new look: every setting is in the card of the open overlay, the colors follow the
  page, and the text reads over any backdrop.

## [0.9.0] - 2026-12-25

### Added

- `progress` on `Modifier.blurredUnderlay` and `ViewUnderlay`: scales the blur and everything the
  underlay draws from 0 to 1, for a blur that follows a drag, predictive back or an animation.
- `cutout` on `Modifier.blurredUnderlay` with `Modifier.underlayCutout`, and
  `ViewUnderlay.setCutout`: one element of the host stays sharp and untinted, for a spotlight or a
  coach mark. The cutout follows the element as it moves or scrolls.
- The accessibility setting "Reduce blur effects" is respected: overlays draw `fallback` while it is
  on.

### Changed

- `ViewUnderlay.onSourceChange` is gone: pass the listener to `View.blurredUnderlay`.
- The deprecated `Modifier.blurredUnderlay` overload kept for old binaries is gone: rebuild against
  this version.
- An `UnderlayState` shared by several overlays shows the one opened last.
- While the host animates under a live `Snapshot` on API 31+, it no longer repaints its whole window
  on every frame.
- On API 26+ a captured `Snapshot` averages every pixel of the host, so text and thin lines under it
  don't shimmer as they scroll.
- Below API 31 the snapshot blur follows `blurRadius` exactly. A radius of a few pixels used to show
  no blur, and a slider moved in visible steps.
- Below API 31 a snapshot blur with a radius above about 27 px takes about a quarter of the time.

### Fixed

- A `Snapshot` dropped because the host turned `FLAG_SECURE` comes back once the flag is cleared.
- An overlay shown, refreshed or moved off `SystemBlur` in the background gets its `Snapshot` on
  return instead of staying on `fallback` or the old picture.
- A `blurRadius` set during a capture that then failed was lost.
- Turning `liveSnapshot` on over a still host left the old snapshot below API 31 and over a
  `SurfaceView`, `TextureView` or `WebView`.
- On API 31+ a live `Snapshot` opened over a host that animates on every frame drew only the tint,
  as did one in a view with `LAYER_TYPE_SOFTWARE`, its own or a parent's.
- A `Snapshot` was shifted when the keyboard panned the host window.
- A `Snapshot` moved, shrank and turned together with an overlay that was scaled or rotated, as
  during `scaleIn`, instead of staying over the host. A live one on API 31+ and any one below API 26
  also ignored a scale set on the host's decor view.
- Below API 26 a live `Snapshot` froze under a dialog shown before its activity's window, such as a
  `DialogFragment` restored after rotation.
- An underlay in an invisible parent redrew on every frame after its window had moved.
- Force dark, which the system applies to apps without a dark theme of their own, recolored the
  `Snapshot`.
- The last pixels at the right and bottom edges of the host were missing from the `Snapshot`.
- A View with a `cornerRadius` under `SystemBlur` lost the blur for a frame on every resize and drew
  its first frame without it.
- A `ComposeView` shown again in a new window, as in a reused `PopupWindow`, kept the underlay of
  the old one and ignored `refresh()`.
- A live `Snapshot` on API 31+ faded in again after every return from the background.
- `View.blurredUnderlay` and `remove()` replaced the view's own padding with the old background's.
- A `shape` that reads Compose state, such as an animated corner, kept its first outline, and one
  with an even-odd fill was drawn without its holes.
- An `UnderlayState` shared by two overlays went to null when one of them closed.

## [0.8.1] - 2026-12-23

### Added

- A baseline profile, so the first overlay doesn't run the library's code cold.

### Changed

- On API 31+ a `Snapshot` is blurred as the overlay draws it. A new `blurRadius` shows in the same
  frame and no longer renders a bitmap on the main thread.
- On API 31+ a live `Snapshot` records and blurs the host again only after the host has drawn, not
  every time the overlay redraws.
- Below API 31 the snapshot blur takes less than half the time, with the same result.
- An invisible `SurfaceView`, `TextureView` or `WebView` no longer makes a live `Snapshot` capture
  the host on every frame.
- A new `onSourceChange` or `blurRadius` under `SystemBlur` no longer redraws the composable.

### Fixed

- On Android 12 a live `Snapshot` with a blur froze instead of following the host.
- `View.blurredUnderlay` on a view already on screen drew `fallback` for one frame.

## [0.8.0] - 2026-12-12

### Changed

- On API 31+ a live `Snapshot` follows the host on the GPU: the overlay draws the host's views
  through `RenderEffect` in the frame after each host frame, with no `PixelCopy` and no capture to
  wait for. A host that holds a `SurfaceView`, `TextureView` or `WebView` is still captured on every
  frame, as is every live snapshot below API 31. While the host animates under the overlay, it
  redraws its whole window instead of a partial update.

## [0.7.0] - 2026-12-12

### Added

- `ViewUnderlay.overlayWindow`: pass `dialog.window` and a View `Dialog` with a `cornerRadius` gets
  `SystemBlur` under its shape, as a Compose `Dialog` does.

## [0.6.0] - 2026-12-12

### Added

- `shape` on `Modifier.blurredUnderlay` and `cornerRadius` on `ViewUnderlay`: the underlay covers
  only that shape, whatever the source. `SystemBlur` blurs under the shape through the window
  background when the underlay fills a translucent window and the shape is a rectangle or a rounded
  rectangle with four equal corners; any other shaped underlay uses `Snapshot`, as does a
  `cornerRadius` in a View `Dialog` or `PopupWindow`.
- `noise` on `Modifier.blurredUnderlay` and `ViewUnderlay`: grain over the backdrop and under the
  tint, from 0, none, to 1.

## [0.5.0] - 2026-10-11

### Added

- `View.blurredUnderlay` for overlays built from Views: `android.app.Dialog`, `DialogFragment`,
  `BottomSheetDialog`, `PopupWindow`. It sets the underlay as the view's background until you call
  `remove()` on the returned `ViewUnderlay`. The radius is in pixels.
- A snapshot that replaces another source fades in over 200 ms. With animations off it appears at
  once.

### Changed

- `blurRadius` is the platform blur radius, the value `Modifier.blur` and `blurBehindRadius` take.
  Snapshots used to blur harder for the same value: about 1.7 times below API 31, slightly above.
  All sources now blur equally hard.
- A host window with `FLAG_SECURE` is captured only into an overlay window that is also secure. A
  snapshot taken before the host turned secure is dropped.
- Targets Kotlin 2.2 and depends on `kotlin-stdlib` 2.2.20, so D8 and R8 from AGP 8.x can read its
  metadata.
- A negative or non-finite `blurRadius` means no blur.
- No longer depends on `activity-compose`.
- `:sample` opens every overlay kind from one dock over a scrolling feed and works in landscape.

### Fixed

- A snapshot threw on every frame when drawn on a software canvas, such as a view with
  `LAYER_TYPE_SOFTWARE`.
- A Compose overlay that moved, such as a popup following its anchor, left the snapshot behind.
- A Compose `Popup` that updated its properties lost the system blur but kept reporting it.
- Changing the radius during a CPU blur started a second blur instead of applying after the first.
- A cancelled CPU blur ran to the end before the next one could start.
- An `UnderlayState` moved to an overlay that replaced another went back to null when the old
  overlay closed.
- Removing the underlay cleared `FLAG_BLUR_BEHIND` and `blurBehindRadius` that the overlay window
  had set itself. It now restores what the window had, and leaves the window alone if the underlay
  never turned the flag on.

## [0.4.0] - 2026-09-12

### Added

- `liveSnapshot` on `blurredUnderlay`. The host window is captured again every time it draws, one
  capture in flight at a time, so a list scrolling under a popup shows through blurred a couple of
  frames behind instead of frozen. Off by default: it costs a `PixelCopy` and a blur per host frame
  for as long as the host keeps drawing. `SystemBlur` is live on its own and ignores it.

### Changed

- `:sample` opens its `Popup` without taking the touches outside it, so the grid scrolls under an
  open popup, and the panel carries a switch for the live snapshot.

## [0.3.1] - 2026-09-10

### Fixed

- `SystemBlur` was reported from the intent to set the window flag, not from the window taking it.
  A `Popup` whose root view had already left the window manager refused the update, and the overlay
  reported a system blur while the host stayed sharp behind it. A refusal now falls through to a
  snapshot, the same way a device with cross-window blur switched off does.
- On a host window whose width or height is not a multiple of four, `PixelCopy` captured the whole
  window into a bitmap that could not hold it at a flat quarter scale, while `decorView.draw()`
  scaled by exactly a quarter. Placement assumes the quarter, so on the `PixelCopy` path the
  backdrop was shifted, and the last one to three columns or rows of the window had none at all.
  Both paths now cover the largest exact quarter that fits.

### Changed

- `:sample` carries the radius slider inside the overlay card as well as in the panel: a `Dialog`
  and a `Popup` swallow the touches outside them, which left re-blurring an open overlay
  unreachable. It also reports whether the device has cross-window blur at all, rather than only
  pointing at Battery Saver once an overlay had already reached `SystemBlur`.

## [0.3.0] - 2026-09-05

### Added

- `UnderlayState.source`: the `UnderlaySource` the overlay carrying the state draws from, as Compose
  state. Null while no overlay carries it, so a badge outside the overlay clears on dismiss without
  hoisting the value from `onSourceChange` by hand. The callback stays for callers without a state.

### Fixed

- The snapshot could spill up to three host pixels past the composable it backs, where its
  placement rounds out to whole snapshot pixels. It is now clipped to the composable.
- On API 31 and above with cross-window blur switched off, opening an overlay captured the host
  window twice: the initial callback of the blur listener repeated the choice `start()` had already
  made. The source is now chosen only when the system's answer changes.
- A detached node kept its `Activity`, `Configuration` and `WindowManager` until it was collected.

## [0.2.0] - 2026-08-29

### Added

- `UnderlayState` and `rememberUnderlayState()`, passed to `Modifier.blurredUnderlay` as `state`.
  `refresh()` captures the host window again, for content that moves underneath an open overlay.
  The snapshot on screen stays until the new one is ready, so a refresh does not flash.

### Changed

- `minSdk` is 23, down from 24 - the floor Compose itself declares. CI runs the instrumentation
  suite on API 23, 26, 28, 31 and 34.
- A capture waits for the frame it was asked from to reach the screen. `UnderlayState.refresh()`
  called right after changing the content underneath now captures that change rather than the
  frame before it.
- The CPU blur radius is the one whose three box passes land closest to the requested Gaussian.
  The previous SVG approximation rounded some radii down to no blur and undershot the rest by up
  to 29%.
- A snapshot that covers only part of the composable is drawn at its capture scale over that part
  instead of being stretched across the whole of it.
- The snapshot is blurred with `RenderEffect` on the GPU from API 31, where the CPU box passes used
  to run. `Snapshot` is reached when the system switches cross-window blur off, which is usually
  battery saver - the moment CPU is least available. Below API 31 the platform ignores
  `RenderEffect`, so the box blur stays.
- `blurredUnderlay` is a `Modifier.Node` element rather than a `@Composable` function, so the
  modifier can be hoisted into a `val` outside composition. Trailing-lambda call sites keep
  compiling; a call that passed `onSourceChange` as a fourth positional argument does not, because
  that position takes `state`. Code built against 0.1.0 needs a rebuild either way.

## [0.1.0] - 2026-08-26

### Added

- `Modifier.blurredUnderlay(blurRadius, tint, fallback, onSourceChange)` — a blurred backdrop for
  overlays rendered in their own window, on API 24 and above.
- Three-step degradation reported through `UnderlaySource`: `SystemBlur` (`FLAG_BLUR_BEHIND`, API
  31+), `Snapshot` (`PixelCopy` of the host window, `decorView.draw()` below API 26) and `Fallback`
  (a solid color). A fourth value, `Pending`, covers the frames where a capture is in flight: only
  the tint is drawn there, so an overlay never flashes an opaque fallback on its way to a snapshot.
- Live fall-through from `SystemBlur` to `Snapshot` when the system disables cross-window blur, via
  `WindowManager.addCrossWindowBlurEnabledListener`.
- Snapshot re-capture when the host window changes size or configuration. Changing only
  `blurRadius` re-blurs the pixels already captured rather than reading the window back again.
- `:sample` application covering all four window kinds: `Dialog`, `Popup`, a translucent activity
  and a plain in-window overlay.
- Instrumentation coverage of every rung of the ladder, run on API 24, 28, 31 and 34: the software
  `decorView` draw, `PixelCopy`, and `FLAG_BLUR_BEHIND`. The step each test asserts follows what the
  device offers, not the API level, so a device with cross-window blur switched off is covered too.

[Unreleased]: https://github.com/timkrest/Underlay/compare/v0.11.0...HEAD
[0.11.0]: https://github.com/timkrest/Underlay/releases/tag/v0.11.0
[0.10.1]: https://github.com/timkrest/Underlay/releases/tag/v0.10.1
[0.10.0]: https://github.com/timkrest/Underlay/releases/tag/v0.10.0
[0.9.0]: https://github.com/timkrest/Underlay/releases/tag/v0.9.0
[0.8.1]: https://github.com/timkrest/Underlay/releases/tag/v0.8.1
[0.8.0]: https://github.com/timkrest/Underlay/releases/tag/v0.8.0
[0.7.0]: https://github.com/timkrest/Underlay/releases/tag/v0.7.0
[0.6.0]: https://github.com/timkrest/Underlay/releases/tag/v0.6.0
[0.5.0]: https://github.com/timkrest/Underlay/releases/tag/v0.5.0
[0.4.0]: https://github.com/timkrest/Underlay/releases/tag/v0.4.0
[0.3.1]: https://github.com/timkrest/Underlay/releases/tag/v0.3.1
[0.3.0]: https://github.com/timkrest/Underlay/releases/tag/v0.3.0
[0.2.0]: https://github.com/timkrest/Underlay/releases/tag/v0.2.0
[0.1.0]: https://github.com/timkrest/Underlay/releases/tag/v0.1.0
