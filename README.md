# Underlay

[![Maven Central](https://img.shields.io/maven-central/v/com.timkrest/underlay?label=Maven%20Central)](https://central.sonatype.com/artifact/com.timkrest/underlay)
[![CI](https://github.com/timkrest/Underlay/actions/workflows/ci.yml/badge.svg)](https://github.com/timkrest/Underlay/actions/workflows/ci.yml)

[Русская версия](README.ru.md)

Blurred backdrop for dialogs and overlays that live in their own window, down to API 23.

<img src="docs/demo.gif" width="300" alt="The sample on a Galaxy S25: a dialog, a popup, a bottom sheet and a View dialog over a blurred feed, then a translucent activity and an in-window overlay drawing the fallback">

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

## Why

A `Dialog` is a separate window, so `Modifier.blur()` inside it can't reach the activity behind
([platform issue](https://issuetracker.google.com/issues/296272625)). Underlay blurs that activity:
with `FLAG_BLUR_BEHIND` on API 31+, with a blurred snapshot everywhere else. Compose UI 1.13 adds
`blurBehindRadius`, which sets the same API 31+ flag.

Unlike haze, it needs no marked Compose subtree. The screen behind can be made of Views or be code
you don't own, and the overlay can be a View `Dialog` or a `PopupWindow`.

[How it works](docs/how-it-works.md), [the article](docs/article-window-boundary.md).

## Install

```kotlin
dependencies {
    implementation("com.timkrest:underlay:0.9.0")
}
```

`minSdk 23`, Java 11 bytecode. Compose runtime and UI come in as `api`.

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

## Following a gesture

```kotlin
val offset = remember { Animatable(0f) }

Modifier.blurredUnderlay(24.dp, tint, fallback, progress = { 1f - offset.value / sheetHeight })
```

`progress`, from 0 to 1, scales the radius and the opacity of everything the underlay draws, so the
blur follows a drag, predictive back or an enter animation. The lambda is read outside composition:
a new value redraws the underlay and recomposes nothing. Values past either end are clamped, `NaN`
counts as 0.

Below API 31 the CPU blurs each radius, and the blur may trail the finger by a frame or two.

## Shape and grain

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
- `blurRadius`, `tint`, `fallback`, `liveSnapshot`, `noise` and `progress` can be set at any time.
- `cornerRadius`, in pixels, stands in for `shape`. For `SystemBlur` under it a View `Dialog` also
  needs `overlayWindow = dialog.window`; a window that doesn't hold the view is ignored. A
  `PopupWindow` with a `cornerRadius` always uses `Snapshot`.
- `setCutout(target, cornerRadius)` cuts out a view of the host, `setCutout(null)` ends it.
- `remove()` restores the old background. Setting another background takes the underlay off too.

## Limits

- Apply the modifier once per window. Without a `shape`, apply it to a composable that fills the
  window: `SystemBlur` blurs everything behind the window, `Snapshot` only the composable. A Compose
  `Dialog` window isn't full-screen by default; the `DialogProperties` in the first snippet make it
  so.
- The snapshot is always of the activity window, even under a dialog opened over another dialog.
- A translucent activity has no host: without `SystemBlur` it draws `fallback`.
- An overlay inside the activity window always draws `fallback`. Use an in-window blur library
  there.
- A `SurfaceView` in the host leaves a hole in the snapshot: its pixels are on a surface of their
  own.
- A `FLAG_SECURE` host is captured only into a secure overlay window. Otherwise the overlay draws
  `fallback` until the flag is cleared. Compose `Dialog` and `Popup` inherit the flag by default.

## Compatibility

Every build checks the public API against [`underlay/api/underlay.api`](underlay/api/underlay.api).
Patch releases don't break it; before 1.0.0 a minor release may, and the changelog says so. A new
parameter on a function taking `Dp` or `Color` changes its mangled JVM name and needs a rebuild.
A new `UnderlaySource` may appear in any release, so a `when` over it needs an `else` branch.

## Sample

One overlay per window kind, with the active source and a radius slider:

```bash
./gradlew :sample:installDebug
```

## Contributing

[CONTRIBUTING.md](CONTRIBUTING.md). The most useful report is which source your device reached.
Contributions are covered by the [CLA](CLA.md).

## License

Apache 2.0, see [LICENSE](LICENSE). Vulnerabilities go through [SECURITY.md](SECURITY.md).
