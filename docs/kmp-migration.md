# Kotlin Multiplatform migration

## Audit and plan

The clean checkout had a JVM simulation library and an Android application with six Kotlin test files across both modules. No README. CLAUDE.md and SPEC.md describe more levels than currently playable. Preserve levels 1–9, Hard variants 1/2/4/5/6/7, Sandbox and the existing placeholder screens for 10–24. Preserve the different latch and circuit settling limits, unwired advanced chips and transient editor state.

1. Keep Gradle 9.9.1, AGP 9.5.1 (built-in Kotlin), Kotlin 2.4.21 and Java 17 bytecode. Split Android host from KMP libraries. Replace Android Compose BOM 2026.09.00 with versioned multiplatform artifacts.
2. Move simulation and kotlin.test suites intact except Integer.toBinaryString. No UI dependency.
3. Share the existing Canvas, long-press pointer gestures, StateFlows, navigation graph, theme and lessons. Replace AndroidViewModel, implicit reflective construction, Bundle reads, BuildConfig access and Context assets. Use one Compose resource for both identical JSON files. No bundled fonts or launcher icon existed.
4. Inject a single Preferences DataStore per process. Preserve Android app.bitbybit, SDK 37/min 26, manifest, string/theme XML, edge-to-edge setup and progress delegate.
5. Exercise desktop first, then Android and SwiftUI hosts, test persistence and document verification.

## Baseline

The wrapper lacked execute permission. Restored it and used temporary Corretto 21 ARM64 because no system JDK was installed. No Android SDK or adb. Installation declined, so Android unit tests and APK require another environment. Xcode 26.4 and an iOS 26.4 simulator are installed.
Standalone :sim:test passed 38/38. Combined Android test/build stopped at SDK discovery.

## Implemented architecture

The old :app is split into :androidApp and :composeApp. Android, JVM desktop and both iOS ARM64 targets consume the same :sim sources. The only simulation source change uses common Kotlin radix conversion on the same masked integer. All original tests moved to commonTest. No gameplay bugs were fixed or levels added.

- Compose Multiplatform 1.13.0 supplies Material 3, UI, resources and bundled Hot Reload. Lifecycle 2.11.0 uses the JetBrains multiplatform coordinates. Navigation Compose 2.9.0 moved to the multiplatform 2.9.2 patch with SavedState readers. Coroutines Swing 1.11.0 supplies the desktop Main dispatcher. DataStore 1.1.7 and serialization JSON 1.9.0 remain. The desktop package uses 1.0.0 for jpackage. Android retains versionCode 1 and versionName 0.1.0.
- App owns the theme and loads the repository using Res.readBytes in a composition-scoped coroutine. docs/levels.json is a relative symlink to the unchanged resource. On Windows use the resource directly if Git checks out symlinks as text. No runtime path depends on the symlink.
- AppViewModel owns save writes. Existing workbench ViewModels use explicit initializers scoped to their navigation entries. Android alone can enable the debug level override. Shared pointer input uses current callbacks and separates clipped hit bounds from the original grid origin, so scrolling does not shift cell coordinates.
- Android keeps preferencesDataStore("progress") under files/datastore/progress.preferences_pb. Desktop creates one store before opening the window. iOS lazily creates one under sandbox Application Support. All use completed_levels, completed_levels_hard and difficulty. Missing difficulty with existing progress still means Normal. Unlocks derive from completed levels. No new board persistence or corruption recovery policy.
- SwiftUI embeds ComposeUIViewController via a static framework built by embedAndSignAppleFrameworkForXcode. Shared safeDrawingPadding handles insets. The first launch aborted in Compose's plist check because Xcode ignored a custom generated key. The explicit Info.plist supplies CADisableMinimumFrameDurationOnPhone and the rebuilt app stayed running.

## Verification on Apple Silicon

| Target | Build and package | Runtime and tests |
|---|---|---|
| macOS ARM64 | Gradle run and packageDmg succeeded, native ARM64 launcher confirmed | Gradle and packaged processes launched. 38 JVM simulation tests and 20 desktop app tests passed. |
| Android | Configured. assembleDebug blocked by missing SDK | No install, upgrade, touch or device checks |
| iOS simulator ARM64 | Xcode Debug .app built and installed | Launched on iPhone 17, iOS 26.4. 38 simulation and 17 app tests passed. |
| iOS ARM64 | Both Kotlin modules compiled | No signed device build or launch |
| Windows x64 | JVM and MSI configured | No Windows host available |

Desktop GameTest runs the shared UI in a test scene. It covers starting Normal, Journey, Level 1 truth table and submission, advancing, opening Hard, selecting Probe, returning to Sandbox, mouse placement, dragging an LED, wiring it, moving it while lit, disconnecting and removing it. Navigation actions run on the Swing event thread. StorageTest checks all 24 IDs, default and legacy saves, Hard completion, resetting difficulty, reopening a real temporary file and invalid bytes. It does not modify the user's game.

Native window inspection timed out. No manual visual or physical input checks are claimed. On each available device repeat the following before release.

- [ ] Compare Start, Journey, chapter locks, lessons and toolbox with docs/screenshots.
- [ ] Complete Normal and Hard, reopen the application and check badges and unlocks.
- [ ] Build in Sandbox, probe signals, test multi-input wiring, drag off-board and cancel a drag.
- [ ] Check physical mouse, trackpad scrolling, window resizing, Retina scaling and mobile touch input.
- [ ] Check iOS safe areas, background and resume, Android Back and existing save upgrades. Watch runtime logs for exceptions.

Xcode warned about generated Swift names for two unused nested simulation types and a bundled ICU object built for simulator 18.5. Older iOS runtime compatibility remains unverified. Gradle reports deprecated features for Gradle 10. Hot Reload tasks were listed but no live edit was tested. The tested host had Xcode installed and no Android SDK.

## Implementation references

[AGP 9 migration](https://kotlinlang.org/docs/multiplatform/multiplatform-project-agp-9-migration.html), [Compose compatibility](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html), [resources](https://kotlinlang.org/docs/multiplatform/compose-multiplatform-resources-setup.html), [lifecycle](https://kotlinlang.org/docs/multiplatform/compose-lifecycle.html), [DataStore](https://developer.android.com/kotlin/multiplatform/datastore) and [Hot Reload](https://kotlinlang.org/docs/multiplatform/compose-hot-reload.html).
