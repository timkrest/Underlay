# How it works

[Русская версия](how-it-works.ru.md)

## Windows

Underlay finds two windows: the overlay's own, which takes the system blur, and the host under it,
which the snapshot captures.

| Called from | Own window | Host window | Best source |
|-------------|------------|-------------|-------------|
| `Dialog`, Material 3 `AlertDialog` | dialog window | activity window | `SystemBlur` |
| `Popup`, `PopupWindow`, `DropdownMenu` | root view added through `WindowManager` | activity window | `SystemBlur` |
| `ModalBottomSheet` | its own window | activity window | `SystemBlur` |
| View `Dialog`, `DialogFragment`, `BottomSheetDialog` | dialog window | activity window | `SystemBlur` |
| Translucent or floating activity | activity window | none, the window below is another activity's | `SystemBlur` |
| Overlay inside the activity window | none | none | `Fallback` |

Without a window of its own the overlay would capture itself, so it draws `fallback`.

## The system blur

`FLAG_BLUR_BEHIND` and `blurBehindRadius` go on the overlay window, and the system blurs everything
behind it, live and at no cost to the app. Underlay follows
`WindowManager.addCrossWindowBlurEnabledListener` and switches between `SystemBlur` and `Snapshot`
as cross-window blur turns on and off. A window that refuses the flag gets `Snapshot`.

A `shape` can't use the flag, which blurs the whole screen. Instead the window gets
`setBackgroundBlurRadius` and a transparent `GradientDrawable` with the shape's corner radius as its
background: the platform blurs only under the background, takes the corners from its outline, and
does so only for a translucent window. Underlay checks before every frame that the shaped
composable still fills the window and that the shape still has one corner radius, and moves to
`Snapshot` when either stops being true.

## The snapshot

The host window is copied at a quarter of its size once the requested frame is drawn: with
`PixelCopy` on API 26+, with `decorView.draw()` below. `PixelCopy` reads four pixels out of sixteen
when it shrinks a window that far, so text would shimmer as it scrolls; it copies at half the size
instead, and the copy is averaged down to a quarter. Up to Android 13 `PixelCopy.request` holds the
thread that calls it until the copy is done, and still it is called on the main one: only that
thread releases the window's surface, and a surface released in the middle of a request kills the
process in native code on Android 9. The copy is blurred with `RenderEffect` on API 31+ and with a
triple box blur on `Dispatchers.Default` below. Until the snapshot is ready only the tint is drawn;
the first snapshot fades in over 200 ms. With `progress` the snapshot turns opaque once the radius
reaches 8 px: a weaker blur would show that the copy is a quarter of the size. A failed recapture
keeps the old snapshot unless the host has resized.

The snapshot is drawn in the coordinates of the host window: the canvas takes the inverse of every
move, scale and turn in the plane of the screen between the overlay and the window. A tilt out of
that plane, such as `rotationY`, tilts the picture as well. The picture stays over the host while
the overlay animates, and the blur keeps its strength on the screen.

A capture the host refuses is a different case from one that fails. A host in the background is
captured on its first frame back, and the old snapshot stays until then. A secure host under an
insecure overlay, or a user who has reduced blur effects, drops the snapshot at once, and the
capture is taken when the refusal ends. Underlay checks for that before every frame of the host and
of the overlay, so nothing polls.

On API 31+ the overlay blurs the copy as it draws it: the copy is recorded once into a `RenderNode`,
and a new radius mostly just replaces the node's effect. The platform keeps the blurred result until the
radius, the copy or the visible area changes, except on Qualcomm OpenGL drivers older than 571,
where every overlay frame blurs again. Android 12 also keeps the blur of a copy that has been
replaced, so every new recording gets a new effect. A software canvas, such as `View.drawToBitmap`
or a view with `LAYER_TYPE_SOFTWARE`, can't draw a `RenderNode` and gets the box blur, computed once
per copy and radius on the thread that draws.

The platform blurs every pixel only up to a sigma of 4. For a stronger blur it first shrinks the
picture by `4 / sigma`, so every new radius lands on another grid, and a host that stands still
trembles under a sheet that is dragged. Underlay never asks for more than that: it halves the picture
itself, exactly in two and as many times as the blur needs, on a grid fixed to the host. A new radius
records the node again only when that number changes. The blurred node always draws into a layer,
however weak the radius, so the overlay fades the picture as a whole and not each view of the host on
its own. Without a radius a live host is drawn at its full size.

`saturation` is a color matrix over the blurred snapshot, under the tint. A `ColorFilter` set on the
background of a view goes on top of it. On API 31+ both join the blur in the node's `RenderEffect`.
A `Paint` holds one filter, so below API 31 and on a software canvas the matrix goes on the paint and
the caller's filter on a layer around it.

An `edge` is a second pass over the first. The same host, the copy or the live recording, is blurred
once more in a node of its own with the edge's weaker radius, and an AGSL shader draws that node
again along the edge. For each pixel the shader takes the nearest side or corner arc, moves the
sample inwards along its normal by `refraction * bend²`, where `bend` falls from 1 at the edge to 0
at `width`, and fades the result out with a smoothstep of `bend`. The pass runs at a quarter of the
size and in the coordinates of the overlay, so the edge turns and scales with it while the host
stays put. A live host is recorded once for both passes. With a `dispersion` the shader takes three
samples, the one for red moved by `1 - dispersion` of the way and the one for blue by
`1 + dispersion`, and keeps one channel of each. Without it there is a single sample.

A `border` is a stroke along the outline of the `shape`, twice as wide as asked for, with the outer
half clipped off. Its paint is gray in `BlendMode.COLOR_DODGE`, which needs opaque pixels under it:
over translucent ones the gray itself is added, hides what shows through and looks like a dark line.
So the dodge is only drawn over an opaque picture. Under the system blur and before the first
snapshot there is none, and the stroke is white with `brightening` as its opacity, which can't darken
anything. A picture that is translucent itself, while the first snapshot fades in, at the weak end of
a gesture or with an alpha on the background of a view, takes two steps: first the tint with the
white border, then a layer with the alpha of the picture, which holds the opaque picture, the tint
and the dodged border. Away from the border that adds up to the same colors as a translucent picture
under the tint, except that a refracting edge fades with the picture as a whole, and the border turns
from one kind into the other without a jump.

The contour of a shape other than a rectangle, plain or rounded, is taken around what the shape
fills, so parts that overlap, like a bubble and its tail, have no stroke between them.

The luminance is measured on pixels of the host before the blur, which hardly moves their average. A
captured snapshot is measured as it is; under the system blur and over a live host, where there is
no copy, the host is captured for the measurement and the copy is dropped. The average under the
bounds of the overlay on the screen is taken off the main thread, then the saturation, the grain and
the tint are applied to that one color, so a new tint needs no new measurement. A measurement starts
at once and holds the next one back for half a second; whatever asks for one in between, a host draw
or a move of the overlay, ends in a single measurement after that.

A live snapshot on API 31+ is not a copy. The overlay records the host's decor view at a quarter of
its size into a `RenderNode`, which keeps references to the host's own render nodes, and draws it
through a second node that carries the `RenderEffect` blur and covers only the overlay's area plus
three sigmas, as far as the blur reaches. It redraws in the frame after each host frame, and an
overlay that redraws over a still host reuses the last recording and its blur. That redraw is asked
for in the animation phase of the next frame, before the host has changed anything for it. The host
is recorded while it has nothing left to draw (`View.isDirty` is false), so the overlay doesn't
record a view the host has yet to record itself; otherwise the previous recording is drawn again.
The first recording, and the first after a resize, doesn't wait for that, but never happens between
a layout request and the layout: the host is then recorded at its own next draw. Its nodes are
shared with the host, so the overlay's renderer can apply a change the host has made but not drawn
yet, and the host would then not repaint that area; the overlay invalidates the host decor in that
case, and the host repaints its whole window. A host with a visible `SurfaceView`, `TextureView` or
`WebView`, whose pixels are not in the render nodes, a secure host under an insecure overlay, and an
overlay drawn in software, by its window or by a `LAYER_TYPE_SOFTWARE` on the view or a parent, are
captured as above. A single software draw of a live overlay, such as `View.drawToBitmap`, gets only
the tint. The host tree is checked for such views on every host frame, so one scrolled into a list
counts too.

A cutout is subtracted from the path the underlay is clipped to. Its bounds are read from the
element on demand: before each frame of the overlay, and in the frame after each frame of the host,
because Compose may lay out while it draws. The overlay redraws only when they have changed, so the
cutout can trail a moving element by a frame. Android 7.0 doesn't scale a path clip with its view,
so there the snapshot under a scaled overlay misses the outline of a cutout or a `shape`.

`blurRadius` is the radius `Modifier.blur`, `blurBehindRadius` and `RenderEffect.createBlurEffect`
take, in window pixels. The snapshot turns it into the platform's Gaussian sigma,
`0.57735 * radius + 0.5`, scaled to the quarter-size copy, so `Snapshot` blurs as hard as
`Modifier.blur`. The box blur weighs the edges of its boxes, so it hits that sigma instead of the
nearest whole box. From a radius of about 27 px both blurs run on a copy half the size, and the
`RenderEffect` halves it again for each doubling of the radius.

`SystemBlur` is the system compositor's own filter and comes out weaker for the same radius: on the
stock Android 14 emulator it reaches about three quarters of that sigma, on Android 17 between 0.7
and 0.95 depending on the radius. Vendors may ship yet another filter, so Underlay passes the radius
on as it is.

## Scope

Underlay is Android-only. On iOS Compose dialogs share the view hierarchy and `UIVisualEffectView`
covers blur; desktop has no `FLAG_BLUR_BEHIND` or `PixelCopy`.
