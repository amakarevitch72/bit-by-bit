# Bit by Bit

Build digital circuits from transistors, test the truth table and unlock chips for later levels. Levels 1–9 are playable. Normal mode uses guided boards. Hard mode gives you parts and a wiring challenge on levels 1, 2, 4, 5, 6 and 7. Sandbox is for free building.

## Run on Apple Silicon

Use a native ARM64 JDK 21. For example, with Homebrew installed, run the following from the repository root in Terminal.

```sh
brew install openjdk@21
export JAVA_HOME="$(brew --prefix openjdk@21)/libexec/openjdk.jdk/Contents/Home"
export PATH="$JAVA_HOME/bin:$PATH"
java -version
./gradlew :composeApp:run
```

With JDK 21 already configured, only the last command is needed. The wrapper downloads Gradle and dependencies on the first run. No Android Studio, Android SDK or emulator is required for desktop. The tested Mac had Xcode installed. Desktop tasks do not build Apple frameworks.

Choose New game → Start Normal game → Start level. Flip A, then B, then A to cover all four AND input combinations. In Sandbox or Hard mode, hold the mouse button until the part lifts before dragging. Click a source, choose Start wire, then click a destination. Dropping a movable non-fixed part outside the board removes it. Only progression is saved.

Compose Hot Reload is bundled. The generated task is `./gradlew :composeApp:hotRunDesktop --mainClass=app.bitbybit.MainKt` (task listed, live reload untested).

## Modules and tests

- `:sim` contains the platform-independent simulation, test runners and common tests.
- `:composeApp` contains the shared game, navigation, ViewModels, editor, save logic and [level data](composeApp/src/commonMain/composeResources/files/levels.json). It hosts the desktop window and builds the iOS framework.
- `:androidApp` contains the Android activity, manifest and launcher resources.
- `iosApp/` contains the SwiftUI host and Xcode project.

```sh
./gradlew :sim:jvmTest :composeApp:desktopTest
./gradlew :sim:iosSimulatorArm64Test :composeApp:iosSimulatorArm64Test
```

The second command requires Xcode and an installed ARM64 iOS simulator runtime.

## Android

Install Android SDK Platform 37, build tools and platform tools. Set ANDROID_HOME or use sdk.dir in untracked local.properties. Use a device or emulator running API 26 or later for installation.

```sh
./gradlew :androidApp:assembleDebug
./gradlew :androidApp:installDebug
```

Expected APK under `androidApp/build/outputs/apk/debug/`. Android verification is pending because this Mac lacked the SDK. To test save compatibility, upgrade over a build signed with the same key without uninstalling or clearing app data.

## iOS

Use Xcode with an ARM64 simulator (tested with Xcode 26.4 and iPhone 17 on iOS 26.4). Open `iosApp/iosApp.xcodeproj`, select iosApp and run on the simulator. The build phase calls Gradle automatically. For a physical device select your development team and a unique bundle identifier.

```sh
./gradlew :sim:compileKotlinIosSimulatorArm64 :composeApp:compileKotlinIosSimulatorArm64
./gradlew :composeApp:compileKotlinIosArm64
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination 'platform=iOS Simulator,name=iPhone 17' -derivedDataPath build/ios build
xcrun simctl boot "iPhone 17"  # skip if already booted
open -a Simulator
xcrun simctl install "iPhone 17" build/ios/Build/Products/Debug-iphonesimulator/iosApp.app
xcrun simctl launch "iPhone 17" app.bitbybit
```

## Desktop distribution

On macOS run `./gradlew :composeApp:packageDmg`. Find the unsigned disk image in `composeApp/build/compose/binaries/main/dmg/`. On Windows x64 use a matching JDK 21 and WiX, then `gradlew.bat :composeApp:run` or `gradlew.bat :composeApp:packageMsi`. Windows is configured and awaits a Windows build.

## Troubleshooting

- If Java cannot be found, set JAVA_HOME in your current shell. For Xcode launched from Finder make sure the JDK is discoverable via `/usr/libexec/java_home -v 21`, or build from Terminal with JAVA_HOME exported.
- If Gradle reports a missing SDK, use the specific desktop tasks above. A full multi-module build includes Android.
- If the named iPhone is unavailable, substitute a name or UDID from `xcrun simctl list devices available`. Run the full Xcode build to copy Compose resources.
- Use one desktop instance at a time. Progress lives in `~/Library/Application Support/BitByBit/progress.preferences_pb` on macOS and `%LOCALAPPDATA%\BitByBit` on Windows.

See [migration notes](docs/kmp-migration.md) for verification details and [product spec](docs/SPEC.md) for game rules.
