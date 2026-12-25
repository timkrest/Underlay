# Underlay

[![Maven Central](https://img.shields.io/maven-central/v/com.timkrest/underlay?label=Maven%20Central)](https://central.sonatype.com/artifact/com.timkrest/underlay)
[![CI](https://github.com/timkrest/Underlay/actions/workflows/ci.yml/badge.svg)](https://github.com/timkrest/Underlay/actions/workflows/ci.yml)

[Русская версия](README.ru.md)

Blurred backdrop for dialogs and overlays that live in **their own window**, down to API 23.

<img src="docs/demo.gif" width="300" alt="The sample on a Galaxy S25: a dialog, a popup, a bottom sheet and a View dialog over a blurred feed, then a translucent activity and an in-window overlay drawing the fallback">

```kotlin
Dialog(
    onDismissRequest = ::dismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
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
        // dialog content
    }
}
```

## Why

A `Dialog` is a separate window, so `Modifier.blur()` inside it can't reach the activity behind
([platform issue](https://issuetracker.google.com/issues/296272625); Compose UI 1.13 adds
`blurBehindRadius`, which is the API 31+ flag below). Underlay blurs that window:
`FLAG_BLUR_BEHIND` on API 31+, a blurred snapshot otherwise. Unlike haze, it needs no marked Compose
subtree: the screen behind can be Views or code you don't own, and the overlay a View `Dialog` or a
`PopupWindow`.

Details: [how it works](docs/how-it-works.md), [the article](docs/article-window-boundary.md).

## Install

```kotlin
dependencies {
    implementation("com.timkrest:underlay:0.9.0")
}
```

`minSdk 23`, Java 11 bytecode. Compose runtime and UI come in as `api`.

## Sources

| Source | When | What is drawn |
|--------|------|---------------|
| `SystemBlur` | API 31+, own window, cross-window blur on | The system blurs behind the window or under the `shape`, the tint on top |
| `Snapshot` | A host window to capture or draw | The host window, captured or drawn live, downscaled ×4 and blurred, under the tint |
| `Pending` | A capture is in flight or waits for the host window to show | The tint only |
| `Fallback` | No own window, no host window, the capture failed, or blur is not allowed | The `fallback` color |

A failed recapture keeps the old snapshot while it still fits the host. Battery saver turns
cross-window blur off, moving open overlays to `Snapshot`. Samsung Galaxy phones and some other
devices lack it and always use `Snapshot`. With "Reduce blur effects" on in the accessibility
settings, or "Allow window-level blurs" off in the developer options, every overlay draws
`Fallback`.

The same `blurRadius` looks a little weaker under `SystemBlur`: the system has its own filter
([how it works](docs/how-it-works.md)).

## State and refresh

```kotlin
val underlay = rememberUnderlayState()

Box(
    modifier = Modifier.blurredUnderlay(
        blurRadius = 16.dp,
        tint = Color.Black.copy(alpha = 0.3f),
        fallback = MaterialTheme.colorScheme.surface,
        state = underlay,
        onSourceChange = { source -> Log.d("underlay", "$source") },
    ),
) {
    Text("${underlay.source}")
    Button(onClick = { underlay.refresh() }) { Text("Refresh") }
}
```

`Snapshot` is retaken when the host resizes, on `refresh()` and, in Compose, on a configuration
change (with Views, call `refresh()`). `liveSnapshot = true` makes it follow the host. On API 31+
the underlay draws the host's views itself on the GPU in the frame after each host frame, with no
capture. Below API 31, and over a host with a visible `SurfaceView`, `TextureView` or `WebView`, it
retakes the snapshot on every host frame instead, a couple of frames behind, for a capture and a
blur per frame. `refresh()` keeps the old snapshot on screen until the new one is ready, and
`source` is null while no overlay uses the state or no window shows it; with several overlays it
follows the one opened last.

## Following a gesture

```kotlin
val offset = remember { Animatable(0f) }

Modifier.blurredUnderlay(
    blurRadius = 24.dp,
    tint = Color.Black.copy(alpha = 0.3f),
    fallback = MaterialTheme.colorScheme.surface,
    progress = { 1f - offset.value / sheetHeight },
)
```

`progress`, from 0 to 1, scales the radius and the opacity of everything the underlay draws, so the
blur follows a drag, predictive back or an enter animation. The lambda is read outside composition:
a new value redraws the underlay and recomposes nothing. Values past either end are clamped, and
`NaN` counts as 0. The snapshot turns opaque once the radius reaches 8 px, since a weaker blur would
show that it is a quarter of the size. Below API 31 the CPU blurs each radius, so the blur may trail
the finger by a frame or two.

## Shape and grain

```kotlin
Modifier.blurredUnderlay(
    blurRadius = 16.dp,
    tint = Color.Black.copy(alpha = 0.3f),
    fallback = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(28.dp),
    noise = 0.05f,
)
```

With a `shape` the underlay covers only that shape on every source: the snapshot, the tint and the
fallback are clipped to it. The system can blur under a shape only through the window background,
so `SystemBlur` needs three things: the composable fills its window, the window is translucent
(`android:windowIsTranslucent` in its theme), and the shape is a rectangle or a rounded rectangle
with four equal corners. Underlay then swaps the window background for a transparent rounded one
and puts the old one back when it lets go. Any other shaped underlay, a popup's included, uses
`Snapshot`, so the blurred area is the same whatever the source. A Compose `Dialog` with default
`DialogProperties` sizes its window to the composable. Its theme is `android:dialogTheme` of the
activity theme, or the activity theme itself with `decorFitsSystemWindows = false`, and stock
dialog themes are not translucent.

`noise` draws a fixed grain over the backdrop and under the tint, on every source, from 0, none, to
1, grain only. A value outside that range throws.

## Keeping an element sharp

```kotlin
val spotlight = rememberUnderlayCutout(shape = CircleShape)

AddButton(Modifier.underlayCutout(spotlight))

Modifier.blurredUnderlay(
    blurRadius = 16.dp,
    tint = Color.Black.copy(alpha = 0.3f),
    fallback = MaterialTheme.colorScheme.surface,
    cutout = spotlight,
)
```

The underlay draws nothing over an element of the host marked with `Modifier.underlayCutout`, for a
spotlight or a coach mark, and the cutout follows the element as it moves or scrolls. The window's
own dim, blur and background still show there. If several elements share a cutout, the last one
placed is cut out. The system blur can't leave out a part of the window, so an underlay with a
cutout uses `Snapshot` or `Fallback`.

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

The underlay becomes the view's background, radius in pixels. `ViewUnderlay` exposes `source`,
`refresh()`, setters and `remove()`, which restores the old background; another background takes the
underlay off as well. `cornerRadius`, in pixels, and `noise` work as `shape` and `noise` above, with
the view in place of the composable, and `progress` as `progress`; `setCutout(target, cornerRadius)`
cuts out a view of the host, and `setCutout(null)` ends it. A View `Dialog` needs
`overlayWindow = dialog.window` for `SystemBlur` under a `cornerRadius`; a `PopupWindow` has no
window to pass and always uses `Snapshot`. A window that doesn't hold the view is ignored. Call it
on the main thread, on your own view, not a `decorView` or a `BottomSheetDialog` sheet. The underlay
keeps the old background's outline and padding, so `clipToOutline` gives it rounded corners.
`onSourceChange` never fires before `blurredUnderlay` returns, and `source` is null while the view
is detached.

## Limits

- Apply the modifier once per window. Without a `shape`, apply it to a composable that fills the
  window: `SystemBlur` blurs everything behind the window, `Snapshot` only the composable. A Compose
  `Dialog` window isn't full-screen by default; the `DialogProperties` in the snippet above make it
  so.
- The snapshot is always of the activity window, even under a dialog opened over another dialog.
- A translucent activity has no host window: without `SystemBlur` it draws `fallback`. An overlay
  inside the activity window always does; use an in-window blur library there.
- A `SurfaceView` in the host leaves a hole in the snapshot: its pixels are on a surface of their
  own.
- A `FLAG_SECURE` host is captured only into a secure overlay window; otherwise `Snapshot` gives way
  to `Fallback` until the flag is cleared. Compose `Dialog` and `Popup` inherit the flag by default.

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
