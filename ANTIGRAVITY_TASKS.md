# ApexAmp UI polish tasks

Goal: make ApexAmp move like Poweramp. Kotlin + Jetpack Compose. Do ONE task at a time, then stop so I can test.

## Rules for every task
- Keep the existing patterns: one `Animatable` / `SeekableTransitionState` progress per transition.
- Read animated values only inside `graphicsLayer {}` or draw lambdas (no per-frame recomposition or relayout).
- Gestures follow the finger 1:1 and pass release velocity into the settle animation. Never wait for drag end to start moving.
- Animate transforms (translation, scale, alpha), not size or font size.
- Don't refactor unrelated code. Build and install with `.\gradlew installPerf` (the perf build; debug builds feel laggy).

## 1. Mini player tap looks like a "refresh" instead of opening
Files: `app/.../player/shell/ApexAmpShellScreen.kt`, `UnifiedBottomDock.kt`, `SharedCoverMorphOverlay.kt`, `nowplaying/TrackArtwork.kt`
Likely causes (from reading the code, not profiled):
- `NowPlayingScreen` is only composed when `playerVisible || isDraggingPlayer`, so it gets built during the first animation frames.
- The player only fades in; it does not travel.
- `SharedCoverMorphOverlay` creates a new `AsyncImage` that can be blank for a frame or two.
- The mini player shrinks away mid-flight, so the target rect keeps moving.
Fix:
- Keep `NowPlayingScreen` composed. When `playerProgress` is about 0, move it off screen (`translationY = height`) so it takes no touches.
- Slide it up like a sheet with `playerProgress`, with alpha as a secondary effect only.
- Capture the start and end cover rects once when the morph starts and keep them fixed.
- Give the overlay and both covers the same Coil memory cache key, so the overlay image is there on frame 1.
Done when: tapping the mini player reads as one motion (cover grows, screen rises), with no flash or pop. Swipe-up and swipe-down still work.

## 2. Swipe up on the Now Playing cover should morph into Lyrics
Files: `nowplaying/SwipeableAlbumArt.kt`, `NowPlayingScreen.kt`, `LyricsScreen.kt`, the shell
Now: the gesture only fires at drag end (`upwardAccum <= -90f`), then Lyrics slides/fades in separately.
Poweramp: the same cover shrinks into the small thumbnail in the lyrics header while the lines come in. About 250 ms opening, 150 ms closing.
Fix:
- Add a `lyricsProgress` Animatable in the shell, dragged directly by the finger, settled by position + velocity.
- Reuse `SharedCoverMorphOverlay`: from the big cover rect to the lyrics header art rect (`LyricsHeaderRow` must report its bounds).
- Hide both real covers while the overlay is flying.
- Reverse it for closing (back button and swipe down on the header).
Done when: I can drag halfway, hold, and reverse, and the cover follows my finger.

## 3. Long-press mini player should scroll to the source list, not jump
Files: `feature/library/.../LibraryScreen.kt`, `components/PinchZoomTrackCollection.kt`
Cause: `LibraryScreen` sets `snapRoute` (instant switch) and the origin scroll uses `grid.scrollToItem(target)`.
Fix:
- When the library is already visible, animate the route change and use `animateScrollToItem`.
- If the target is far away, first `scrollToItem` to about 15 items short of it, then animate the rest.
- Keep it instant only when the library is hidden behind Now Playing during a drag-down.
- Center the target row and leave it highlighted.
Done when: long-press visibly glides to the playing song.

## 4. Tapping a lyrics line should scroll smoothly to it
File: `player/.../LyricsScreen.kt`
Cause NOT confirmed. Add a log first. Suspects: the `!listState.isScrollInProgress` guard, or `activeIdx` flickering after the seek (the position clock resyncs about every 450 ms) which cancels and restarts the scroll effect.
Fix:
- On tap, set the tapped line as active immediately and ignore older positions until the seek lands.
- Scroll right away: if the item is in `listState.layoutInfo.visibleItemsInfo`, `animateScrollBy(item.offset - anchorPx, tween(320))`, else `animateScrollToItem`. (`activeIdx + 1` because the header is item 0.)
- Replace the hardcoded `-210` px with a dp-based anchor.
Done when: tapping any visible line glides it to the reading position.

## 5. Home category list still has the old pinch zoom
File: `feature/library/.../components/LibraryHomeView.kt`
It uses `pinchToStepZoom` (tiny scale, fires before fingers lift). Switch it to `ZoomMorphContent`, the same as `PinchZoomMediaGrid`.

## 6. Bottom sheets vanish with no close animation
Files: the shell, `SettingsMenuSheet.kt`, `nowplaying/QueueBottomSheet.kt`
On row or track selection, call `sheetState.hide()` first, then remove the sheet from composition.

## 7. Queue should open at the current song
File: `QueueBottomSheet.kt`
`rememberLazyListState(initialFirstVisibleItemIndex = (currentIndex - 2).coerceAtLeast(0))`.

## 8. Folder view behaves differently from other lists
File: `components/FolderBrowserView.kt`
Its track rows have no active highlight, no scroll-to-current, no cover morph target, no pinch zoom and no scrollbar. Reuse what `PinchZoomTrackCollection` does.

## 9. Long titles are cut off
Poweramp scrolls them. Add `Modifier.basicMarquee()` to the title on Now Playing and the mini player (not on list rows).

## 10. Scrolling waveform jumps when the song changes
Files: `ScrollingWaveformSeekBar.kt`, `WaveformMorph.kt`
Bar heights already morph; also animate the scroll position back to the start instead of snapping.
