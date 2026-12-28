# How to blur what's behind a Compose dialog, down to API 23

[Русская версия](article-window-boundary.ru.md)

A designer sent me a mockup: a card over a feed, frosted glass under the card. I put
`Modifier.blur()` on it, and the dialog blurred itself: the card's own contents went soft, and the
feed behind it stayed perfectly sharp.

Reordering the modifiers gave the same result. So did wrapping the whole thing in a `Box` and moving
the modifier up to the parent.

Nothing is broken. The dialog is a separate window, and the rest of this post is about that
boundary and how to get around it, from API 23 up.

## Why a modifier can't reach the backdrop

A Compose `Dialog` isn't a `Box` on top of the screen. It's an `android.view.Window`, a separate
window with its own `ViewRootImpl`, its own surface and its own render node tree. The dialog's
composition lives inside that window. The feed you want blurred lives in the activity's window.

In-window blur works on a layer: a modifier marks a subtree, the library grabs what that subtree
drew and blurs it. `Modifier.blur()`, Cloudy and imla all do that inside the window the modifier
lives in — the activity window's layer isn't theirs to read.

A library can carry its own recording across the boundary instead: haze records the subtree you mark
with `hazeSource` and replays it under the effect in the dialog's window. That works when the
backdrop is Compose you own and can mark. When it's a View hierarchy, a screen you don't own, or an
overlay that isn't a subcomposition of it, there's nothing to mark and the boundary is back.

![Two windows, two render node trees; a modifier stops at the dialog's edge](window-boundary.svg)

Google closed [the issue for this](https://issuetracker.google.com/issues/296272625) in August 2026:
Compose UI 1.13, in beta as I write this, adds `blurBehindRadius` to `DialogProperties` and
`PopupProperties`. That's the first of the two options below, with the same limits.

Either way the fix lives outside the composition. There are two options:

1. Ask the system to blur whatever is behind the window. That's `FLAG_BLUR_BEHIND`.
2. Capture the other window's content into a bitmap and blur it yourself.

The first is cheaper. The second is what you fall back to when the first isn't available.

## Step one: the system

`FLAG_BLUR_BEHIND` is an old flag. It spent about a decade deprecated and doing nothing, then API 31
brought it back together with `blurBehindRadius`. The system blurs everything behind the window,
live, on the GPU, and the app doesn't pay for it. SurfaceFlinger does.

A dialog owns a `Window`, so the flag goes straight on it:

```kotlin
window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
window.attributes = window.attributes.apply { blurBehindRadius = radiusPx }
```

A `Popup` has no `android.view.Window` object, but as far as `WindowManager` is concerned it's a
window of its own: the root view goes in through `addView` with `WindowManager.LayoutParams`
attached. Same fields, only you push them through `updateViewLayout`:

```kotlin
val params = rootView.layoutParams as WindowManager.LayoutParams
params.flags = params.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
params.blurBehindRadius = radiusPx
windowManager.updateViewLayout(rootView, params)
```

In Compose the dialog's window is `(LocalView.current.parent as DialogWindowProvider).window`; from
1.13 it's `DialogProperties(blurBehindRadius = 16.dp)`, and the same `blurBehindRadius` on
`PopupProperties`. Both set the flag for you. There's also `Window.setBackgroundBlurRadius()`,
`backgroundBlurRadius` in 1.13: it blurs only under the window's own background, for a frosted
card with a sharp screen around it, while blur behind softens the whole screen. Underlay uses blur
behind.

Cross-window blur can switch off while your app is running. Battery saver kills it:
`isCrossWindowBlurEnabled` turns `false` and the flag stops meaning anything. The device is the
same, API 31 hasn't gone anywhere, and there's no blur.

And some OEMs never turn it on in the first place. My Galaxy S25 Ultra on Android 16, September
2026, has `mBlurEnabled=false`, because One UI doesn't set
`ro.surface_flinger.supports_background_blur`. It isn't battery saver or some accessibility
setting: the property is just empty, so `FLAG_BLUR_BEHIND` does nothing on that phone. Two
commands check yours, and this is what the S25 answers:

```
$ adb shell getprop ro.surface_flinger.supports_background_blur

$ adb shell dumpsys window | grep mBlurEnabled
  mBlurEnabled=false
```

On the Redmi 9C next to it, Android 11, the second line doesn't exist at all: below API 31 there's
nothing to switch, and the snapshot is the only option.

The system does tell you when it flips:

```kotlin
windowManager.addCrossWindowBlurEnabledListener { isEnabled -> ... }
```

and it can fire while the overlay is open.

## Step two: a snapshot of the other window

If the system won't blur, you do it yourself. The activity window, the host from here on, is
reachable after all: a modifier inside the dialog's composition can't draw what's in it, but
`LocalActivity.current?.window` is a plain reference you can hold.

`PixelCopy.request(window, bitmap, callback, handler)` copies a window's content into a bitmap. The
`Window` overload has been around since API 26. It reads straight off the surface, so hardware
bitmaps don't bother it. The callback makes it look asynchronous, but up to Android 13 `request()`
holds the calling thread until the copy is done. Moving it off the main thread is a trap: if the
window closes meanwhile, its surface is gone, and on Android 9 the process dies in native code,
where no `catch` helps.

Below API 26 all that's left is `decorView.draw(canvas)` into a software canvas, and it has a catch.
`draw()` throws

```
IllegalArgumentException: Software rendering doesn't support hardware bitmaps
```

as soon as there's a single image on screen decoded into a hardware bitmap, which is what Coil does
by default from API 26 on. So on API 26+ it won't save you: if `PixelCopy` failed, `draw()`
on a screen with images fails right after it. It does work on API 23–25, where hardware bitmaps
don't exist yet.

### What to capture, and what to blur it with

The capture is downscaled 4× before blurring. There's no point blurring a full-screen bitmap, the
result is going to be blurry anyway, and a 4× downscale takes 94% of the pixels out of the job.

The blur itself depends on the API level:

- On API 31+ it's a `RenderNode` with a `RenderEffect`, so the GPU blurs it. Same
  API 31 the system blur needs, and this is the path that picks up the devices where the system
  refused: battery saver switches off cross-window blur, but it leaves a `RenderEffect` inside your
  own window alone.
- Below that it's three box blurs in a row on `Dispatchers.Default`. Three of them are a good enough
  approximation of a Gaussian, and each one is a sliding window, so the cost is O(1) per pixel
  whatever the radius.

The downscale has a trap of its own. Ask `PixelCopy` for a quarter-size bitmap and it samples
bilinearly, so it reads four pixels out of every sixteen: a thin line comes out at double strength
or not at all depending on where it falls, and text shimmers while the list scrolls. Copying at half
the size and averaging pairs of pixels once more fixes that, because at exactly 2:1 the bilinear
sample is the average.

`blurRadius` is the radius `RenderEffect.createBlurEffect` takes, and it becomes a Gaussian sigma
the same way, `sigma = 0.57735·radius + 0.5`, scaled down to the ×4 capture. On the CPU three boxes
of radius `r` give

```
sigma = sqrt(r·(r + 1))
```

and a whole `r` hits only a few sigmas: below about 4 px there would be no blur at all, and a radius
slider would move in steps. So each box also takes a fraction of one more pixel on either side,
which makes sigma continuous for the price of two multiplications.

`blurBehindRadius` takes the same number but not the same filter. SurfaceFlinger has its own, and on
stock Android it comes out weaker: on the emulators it was about three quarters of that sigma on
Android 14 and 0.7 to 0.95 on Android 17. You can see it when battery saver moves an open overlay
from the system blur to the snapshot.

The boxes average premultiplied channels. If you average the unpremultiplied ones, a transparent
neighbor drags its color into the result and you get a colored fringe along the edge of a
translucent window.

## Before the snapshot arrives, and when it never does

Between the overlay appearing and the snapshot being ready there's a frame boundary, a `PixelCopy`
and a blur. If you paint a solid color in that gap, you get a flash. So while the capture is in
flight only the tint gets drawn: the host shows through sharp and then settles into the blur. I
treat that as a state of its own rather than a loading placeholder. The snapshot then fades in over
200 ms.

A solid color only appears if the capture fails outright.

## Underlay

I put all of the above into a library.

```kotlin
implementation("com.timkrest:underlay:0.10.1")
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
        // dialog content
    }
}
```

Overlays built from Views get the same thing as the background of their root view, with the radius
in pixels:

```kotlin
view.blurredUnderlay(
    blurRadius = 16f * resources.displayMetrics.density,
    tint = 0x4D000000,
    fallback = surfaceColor,
)
```

`minSdk 23`, Apache 2.0, [github.com/timkrest/Underlay](https://github.com/timkrest/Underlay).

<img src="snapshot.png"
     width="300"
     alt="A dialog over a feed of cards, its backdrop blurred from a snapshot of the activity window">

The modifier figures out which window it was called from and whether there's a host window
underneath, then takes the best thing available. Step one from above is `SystemBlur`, step two is
`Snapshot`:

| Source | Requires | What it costs |
| --- | --- | --- |
| `SystemBlur` | API 31+, its own window, cross-window blur on | nothing, for the app |
| `Snapshot` | API 23+, a reachable host window | frozen, or following the host with `liveSnapshot` |
| `Pending` | — | only the tint until the capture lands |
| `Fallback` | — | a solid color |

You can see which one won from outside, through a callback or as Compose state:

```kotlin
val underlay = rememberUnderlayState()

Modifier.blurredUnderlay(
    blurRadius = 16.dp,
    tint = Color.Black.copy(alpha = 0.3f),
    fallback = MaterialTheme.colorScheme.surface,
    state = underlay,
    onSourceChange = { source -> ... },
)

// underlay.source — the active UnderlaySource
// underlay.refresh() — capture the host window again
```

Log it: that is how you learn how many users get a snapshot instead of the system blur.

## Who gets what

| Called from | Own window | Host window | Best source |
| --- | --- | --- | --- |
| `Dialog`, Material 3 `AlertDialog` | the dialog window | the activity window | `SystemBlur` |
| `Popup`, `PopupWindow`, `DropdownMenu` | a root view added through `WindowManager` | the activity window | `SystemBlur` |
| `ModalBottomSheet` | its own window | the activity window | `SystemBlur` |
| View `Dialog`, `DialogFragment`, `BottomSheetDialog` | the dialog window | the activity window | `SystemBlur` |
| Translucent activity | the activity window | none, what's under it is another activity | `SystemBlur` |
| Plain overlay inside the activity | none | none | `Fallback` |

About the last row: without a window of its own, the host window would be the caller's own window,
so the snapshot would bake the overlay into its own backdrop. That's the case for an in-window
library, and the two combine fine: Underlay draws the backdrop from the other window, the in-window
library does the live effect on top of yours.

A translucent activity does own a window but has no host: what's under it is another activity, and
there's no way to get hold of that activity's `Window`, so `PixelCopy` has nothing to copy. It falls
from `SystemBlur` straight to `Fallback`, skipping `Snapshot`.

<img src="fallback.png"
     width="300"
     alt="A translucent activity drawing the solid fallback color, with no host window to capture">

## Something to poke at

`:sample` has one button per kind of window (`Dialog`, `Popup`, a Material 3 bottom sheet, a View
`Dialog`, translucent activity, plain in-window overlay) over a grid of hardware bitmaps. A badge
shows which source won and a slider changes the radius.

The interesting bit is manual: open an overlay on API 31+ and turn battery saver on. The badge
switches from `System blur` to `Snapshot` and the picture doesn't flash, because the capture
arrives under the tint.

```bash
./gradlew :sample:installDebug
```

## Limits

The snapshot is frozen by default. It's taken when the overlay opens, again on a configuration
change (rotation, split-screen) and whenever you call `refresh()`. For a list scrolling under a
popup there's `liveSnapshot = true`. On API 31+ the overlay draws the host's own view tree at a
quarter size and blurs it on the GPU, one frame behind the host, with no copy at all. Over a
`SurfaceView`, `TextureView` or `WebView`, whose pixels aren't in that tree, and below API 31 the
host window is captured again every time it draws instead, a couple of frames behind: a `PixelCopy`
and a blur per host frame for as long as the host keeps drawing, which is why it's off by default.

`FLAG_BLUR_BEHIND` is a window flag, so `SystemBlur` blurs everything behind the overlay window,
while `Snapshot` only blurs what's behind the composable. Put the modifier on a composable that
fills the overlay window and both steps draw the same picture. A Compose `Dialog` window isn't
full-screen by default; the `DialogProperties` in the snippet above make it so.

The host is always the activity window. For a dialog opened over another dialog, the snapshot
captures the activity and skips the dialog in between. `SystemBlur` doesn't have that seam.

A `FLAG_SECURE` host is captured only into an overlay window that is secure too; otherwise
`Snapshot` gives way to `Fallback`. Compose `Dialog` and `Popup` inherit the flag by default.

I'm not planning Kotlin Multiplatform. The boundary is an Android thing. On iOS blur behind a view
is UIKit's job (`UIVisualEffectView`), and desktop has nothing like `FLAG_BLUR_BEHIND` or
`PixelCopy`. The only part that would port is the box blur, and that's one small file.

Until 1.0 the public API may change, and the changelog will say what to write instead.

## What I'm missing

Data from other people's devices. The step gets chosen on the user's phone, and all I have is the
S25 Ultra, the Redmi 9C and the emulators CI runs on API 23, 26, 28, 31, 34 and 36.

If you install it, tell me: what's your `minSdk`, what did `mBlurEnabled` say, and what did
`onSourceChange` report? Most of all I want to know whether One UI is alone in this. If cross-window
blur is off on other flagships too, then `SystemBlur` is the lucky case and the snapshot is what
today's flagships actually get.

Answers go in [this thread](https://github.com/timkrest/Underlay/discussions/1).

- [github.com/timkrest/Underlay](https://github.com/timkrest/Underlay)
- [The issue in Google's tracker](https://issuetracker.google.com/issues/296272625)
