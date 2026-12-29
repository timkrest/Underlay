<div align="center">

# Underlay

Blurred backdrop for dialogs, popups and sheets that live in their own window.<br>
The system blur where the device has one, a blurred snapshot everywhere else.

[![Maven Central](https://img.shields.io/maven-central/v/com.timkrest/underlay)](https://central.sonatype.com/artifact/com.timkrest/underlay)
[![CI](https://github.com/timkrest/Underlay/actions/workflows/ci.yml/badge.svg)](https://github.com/timkrest/Underlay/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
[![API 23+](https://img.shields.io/badge/API-23%2B-brightgreen)](https://developer.android.com/tools/releases/platforms)

[English](README.md) · [Русский](README.ru.md)

<img src="docs/demo.gif" alt="The sample: a dialog over a blurred feed, a live popup with a refracting edge, a bottom sheet, a spotlight, and a popup over a page of text" width="300">

</div>

The recording is the sample on an API 34 emulator: a dialog under the system blur, a popup whose
live snapshot follows the feed and refracts along its edge, a bottom sheet, a spotlight on the panel,
and a popup over a page of text, where the text of the card turns dark.

## Quick start

```kotlin
dependencies {
    implementation("com.timkrest:underlay:0.11.0")
}
```

```kotlin
Dialog(
    onDismissRequest = ::dismiss,
    properties = DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
    ),
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .blurredUnderlay(
                blurRadius = 16.dp,
                tint = Color.Black.copy(alpha = 0.3f),
                fallback = MaterialTheme.colorScheme.surface,
            ),
    ) {
        DialogContent()
    }
}
```

`minSdk 23`, Java 11 bytecode. Compose runtime and UI come in as `api`.

## Why

A `Dialog` is a separate window, so `Modifier.blur()` inside it can't reach the activity behind
([platform issue](https://issuetracker.google.com/issues/296272625)). Underlay blurs that activity:
with `FLAG_BLUR_BEHIND` on API 31+, with a blurred snapshot everywhere else. Compose UI 1.13 adds
`blurBehindRadius`, which sets the same API 31+ flag.

## Features

- Compose `Dialog`, `Popup` and `ModalBottomSheet`, [View](#views) `Dialog`, `DialogFragment` and
  `PopupWindow`.
- The screen behind can be made of Views or be code you don't own. Unlike haze, Underlay needs
  nothing in it marked.
- The backdrop can [follow the screen behind](#state-and-refresh) as it scrolls or animates.
- The blur can [follow a gesture](#following-a-gesture), such as predictive back.
- The backdrop can take a [shape, a grain and more or less color](#shape-grain-and-saturation),
  [refract along its edge](#refraction-along-the-edge) and get a [light border](#a-light-border), and
  [one element](#keeping-an-element-sharp) can stay sharp.
- The underlay can tell [how bright the backdrop is](#text-over-the-backdrop), to pick a text color
  over it.
- "Reduce blur effects" and `FLAG_SECURE` are respected.

## Sources

The host is the activity window under the overlay.

| Source | When | What is drawn |
|--------|------|---------------|
| `SystemBlur` | API 31+, the overlay has its own window, cross-window blur is on | The system blur behind the window or under the `shape`, then the tint |
| `Snapshot` | There is a host to capture | The blurred host, then the tint |
| `Pending` | The first capture is in flight, or the host isn't on screen yet | The tint |
| `Fallback` | No own window, no host, a failed capture, or blur is not allowed | The `fallback` color |

Samsung Galaxy phones and some other devices have no cross-window blur and always use `Snapshot`.
Battery saver turns it off, and open overlays move to `Snapshot`.

With "Reduce blur effects" on in the accessibility settings, or "Allow window-level blurs" off in
the developer options, every overlay draws `Fallback`.

The same `blurRadius` looks a little weaker under `SystemBlur`: the system has its own filter.

## State and refresh

```kotlin
val underlay = rememberUnderlayState()

Box(
    modifier = Modifier.blurredUnderlay(
        blurRadius = 16.dp,
        tint = tint,
        fallback = fallback,
        state = underlay,
        onSourceChange = { source -> Log.d("underlay", "$source") },
    ),
) {
    Text("${underlay.source}")
    Button(onClick = { underlay.refresh() }) { Text("Refresh") }
}
```

`source` is null while no overlay uses the state or no window shows it. With several overlays it
follows the one opened last.

The snapshot is retaken when the host resizes, on `refresh()` and, in Compose, on a configuration
change. With Views, call `refresh()` for that. The old snapshot stays on screen until the new one is
ready, and also when a recapture fails, as long as it fits the host.

`liveSnapshot = true` makes the snapshot follow the host. On API 31+ the underlay draws the host's
views itself on the GPU, one frame behind and without a capture. Below API 31, and over a host with
a visible `SurfaceView`, `TextureView` or `WebView`, it captures and blurs every host frame instead,
and runs a couple of frames behind.

## Text over the backdrop

```kotlin
var luminance by remember { mutableFloatStateOf(0f) }

Box(Modifier.blurredUnderlay(16.dp, tint, fallback, onLuminanceChange = { luminance = it })) {
    Text("Title", color = if (luminance > 0.18f) Color.Black else Color.White)
}
```

`onLuminanceChange` gets the relative luminance of what the underlay draws, from 0, black, to 1,
white, on the scale of `Color.luminance()`. Black text has more contrast than white above 0.18. It
is an estimate, one number for the whole underlay: the average color of the host under its bounds on
the screen, with the saturation, the grain and the tint as they are at the end of a gesture. A
`ColorFilter` on the background of a view doesn't count.

It is called once the host has been measured and then on every change, at most twice a second while
the host or the overlay moves. A `Fallback` reports the luminance of `fallback` with the grain.

Under `SystemBlur` and a live snapshot the host is captured just to be measured, so leave the
callback out when you don't need it. Under `SystemBlur` nothing is reported where there is no host
to capture: over a `FLAG_SECURE` window and from a translucent activity.

## Following a gesture

```kotlin
val offset = remember { Animatable(0f) }

Modifier.blurredUnderlay(24.dp, tint, fallback, progress = { 1f - offset.value / sheetHeight })
```

`progress`, from 0 to 1, scales the radius and the opacity of everything the underlay draws, so the
blur follows a drag, predictive back or an enter animation. `saturation` moves with it, from 1 to
its own value, and `edge` refracts and blurs in proportion. The lambda is read outside composition:
a new value redraws the underlay and recomposes nothing. Values past either end are clamped, `NaN`
counts as 0.

Below API 31 the CPU blurs each radius, and the blur may trail the finger by a frame or two.

## Shape, grain and saturation

```kotlin
Modifier.blurredUnderlay(16.dp, tint, fallback, shape = RoundedCornerShape(28.dp), noise = 0.05f)
```

With a `shape` everything the underlay draws is clipped to it, whatever the source. `SystemBlur`
under a shape needs all of these, otherwise the underlay uses `Snapshot`:

- The composable fills its window.
- The window is translucent: `android:windowIsTranslucent` in its theme.
- The shape is a rectangle or a rounded rectangle with four equal corners.

The system blurs only under the window background, so Underlay swaps it for a transparent rounded
one and puts the old one back when it lets go. A popup has no background to swap and always uses
`Snapshot`.

A Compose `Dialog` with default `DialogProperties` sizes its window to the composable. Its theme is
`android:dialogTheme` of the activity theme, or the activity theme itself with
`decorFitsSystemWindows = false`. Stock dialog themes are not translucent.

`noise` draws a fixed grain under the tint on every source, from 0, none, to 1, grain only. A value
outside that range throws.

```kotlin
Modifier.blurredUnderlay(16.dp, Color.White.copy(alpha = 0.55f), fallback, saturation = 1.8f)
```

`saturation` sets how colorful the host is in a `Snapshot`: 0 is gray, 1, the default, leaves it as
it is, and more than 1 brings back the color a light `tint` washes out. The tint, the grain and
`fallback` don't change. The system blur can't change colors, so `saturation` has no effect under
`SystemBlur` and doesn't move the underlay to `Snapshot`. A value that is negative or not finite
throws.

## Refraction along the edge

```kotlin
val glass = RoundedCornerShape(28.dp)

Modifier.clip(glass).blurredUnderlay(16.dp, tint, fallback, shape = glass, edge = UnderlayEdge())
```

With an `edge` the host shows through more clearly along the edge of the underlay and is pulled
inwards, as through the rim of a glass:

- `width`, 14 dp by default, is how far in from the edge the effect reaches, fading out on the way.
- `refraction`, 10 dp, is how far the host is shifted at the very edge.
- `blurRadius`, 2 dp, is the blur of the host there, in place of the underlay's own.
- `dispersion`, 0, is the share of `refraction` by which red is shifted less than green and blue
  more, up to 1. It leaves a colored fringe where light meets dark.

`width`, `refraction` and the shift of blue stop at half the shorter side of the underlay. A length
that is negative or not finite throws, and so does a `dispersion` outside 0 to 1. The edge follows
the `shape`: a rectangle or a rounded one, whose corners may differ but have to be round. Any other
shape gets no edge, and without a `shape` it runs along the bounds of the composable.

The edge needs a `RuntimeShader`, so it is drawn on API 33+ and not on a software canvas. The system
blur can't refract, so where the edge is drawn the underlay uses `Snapshot` or `Fallback`; where it
isn't, `edge` changes nothing.

## A light border

```kotlin
val glass = RoundedCornerShape(28.dp)
val border = UnderlayBorder(width = 1.5.dp, brightening = 0.4f)

Modifier.clip(glass).blurredUnderlay(16.dp, tint, fallback, shape = glass, border = border)
```

A `border` brightens the underlay along the inside of its outline, on top of the tint. `width` is how
far in it reaches, `brightening` goes from 0, no border, to 1. A length that is negative or not
finite throws, and so does a `brightening` outside 0 to 1.

Over a `Snapshot` and over an opaque `fallback` the border is a color dodge: it divides the colors
under it by `1 - brightening`, so light ones flare up and black stays black. Under `SystemBlur` and
in `Pending` the underlay has no picture to dodge, and the border is white with `brightening` as its
opacity. While the picture is translucent, as a `Snapshot` that fades in or either of the two at the
weak end of a gesture, the border is a mix of both.

The border follows any `shape`, and without one the bounds of the composable. A cutout has no border
in it or around it. The border doesn't change the source and doesn't count in `onLuminanceChange`. It
is drawn on API 29+.

## Keeping an element sharp

```kotlin
val spotlight = rememberUnderlayCutout(shape = CircleShape)

AddButton(Modifier.underlayCutout(spotlight))

Modifier.blurredUnderlay(16.dp, tint, fallback, cutout = spotlight)
```

The underlay draws nothing over a host element marked with `Modifier.underlayCutout`, for a
spotlight or a coach mark. The cutout follows the element as it moves or scrolls. The window's own
dim, blur and background still show there. If several elements share a cutout, the last one placed
is cut out.

The system blur can't leave out a part of the window, so an underlay with a cutout uses `Snapshot`
or `Fallback`.

## Views

```kotlin
class FrostedDialogFragment : DialogFragment(R.layout.frosted_dialog) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        dialog?.window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        dialog?.window?.setDimAmount(0f)
        view.blurredUnderlay(
            blurRadius = 16f * resources.displayMetrics.density,
            tint = 0x4D000000,
            fallback = requireContext().getColor(R.color.surface),
        )
    }
}
```

The underlay becomes the view's background, and the radius is in pixels. Call `blurredUnderlay` on
the main thread and on your own view, not on a `decorView` or a `BottomSheetDialog` sheet. The
outline and padding of the old background stay, so `clipToOutline` gives the underlay its rounded
corners.

The call returns a `ViewUnderlay`:

- `source` and `refresh()` work as in Compose. `source` is null while the view is detached, and
  `onSourceChange` never fires before `blurredUnderlay` returns.
- `blurRadius`, `tint`, `fallback`, `liveSnapshot`, `noise`, `saturation` and `progress` can be set
  at any time.
- `cornerRadius`, in pixels, stands in for `shape`. For `SystemBlur` under it a View `Dialog` also
  needs `overlayWindow = dialog.window`; a window that doesn't hold the view is ignored. A
  `PopupWindow` with a `cornerRadius` always uses `Snapshot`.
- `onLuminanceChange` takes a listener for [the luminance of the backdrop](#text-over-the-backdrop).
- `setEdge(width, refraction, blurRadius, dispersion)`, with the lengths in pixels, refracts the host
  along the edge, `removeEdge()` ends it.
- `setBorder(width, brightening)`, with the width in pixels, draws a light border, `removeBorder()`
  ends it.
- `setCutout(target, cornerRadius)` cuts out a view of the host, `setCutout(null)` ends it.
- `remove()` restores the old background. Setting another background takes the underlay off too.

## Limits

- Apply the modifier once per window. Without a `shape`, apply it to a composable that fills the
  window: `SystemBlur` blurs everything behind the window, `Snapshot` only the composable. A Compose
  `Dialog` window isn't full-screen by default; the `DialogProperties` in the first snippet make it
  so.
- The snapshot is always of the activity window, even under a dialog opened over another dialog, and
  the luminance is measured on it too.
- A translucent activity has no host: without `SystemBlur` it draws `fallback`.
- An overlay inside the activity window always draws `fallback`. Use an in-window blur library
  there.
- A `SurfaceView` in the host leaves a hole in the snapshot: its pixels are on a surface of their
  own. A `border` across the hole, or past the edge of the host window, is a gray line.
- A `FLAG_SECURE` host is captured only into a secure overlay window. Otherwise the overlay draws
  `fallback` until the flag is cleared. Compose `Dialog` and `Popup` inherit the flag by default.

## Compatibility

Every build checks the public API against [`underlay/api/underlay.api`](underlay/api/underlay.api).
Patch releases don't break it; before 1.0.0 a minor release may, and the changelog says so. A new
parameter on a function taking `Dp` or `Color` changes its mangled JVM name and needs a rebuild.
A new `UnderlaySource` may appear in any release, so a `when` over it needs an `else` branch.

## Sample

```bash
./gradlew :sample:installDebug
```

The sample opens one overlay per window kind over a feed, a page of text or a photo. The card in the
overlay shows the active source and the luminance, and switches `liveSnapshot`, `noise`,
`saturation`, `edge` and `border`; a switch that changes nothing under the active source is
disabled. The photo is by the National Cancer Institute, in the public domain.

## Documentation

| Page | What is in it |
|------|---------------|
| [How it works](docs/how-it-works.md) | The windows, the system blur, the snapshot and the blur math |
| [How to blur what's behind a Compose dialog](docs/article-window-boundary.md) | An article on why a blur stops at the edge of a window |
| [Changelog](CHANGELOG.md) | What changed in each release |

[CONTRIBUTING.md](CONTRIBUTING.md) covers how to build the project and what to check before a pull
request. The most useful report is which source your device reached. Contributions are covered by
the [CLA](CLA.md).

## License

Apache 2.0, see [LICENSE](LICENSE). Vulnerabilities go through [SECURITY.md](SECURITY.md).
