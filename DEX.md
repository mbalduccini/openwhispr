# OpenWhispr DeX for Android

Use the `dex` branch for the daily build. It combines [external-display dictation](https://github.com/OpenWhispr/openwhispr/pull/4016) and [display scaling and resizable setup](https://github.com/OpenWhispr/openwhispr/pull/4018) with a local build script. Each PR has its own branch and can be reviewed independently. One checkout is enough.

## Build

From the checkout root on Linux x86-64, run

```bash
bash build-dex.sh
```

The standalone ARM64 APK is `~/Downloads/OpenWhispr-DeX/OpenWhispr-DeX.apk`. The script never contacts a phone. Use `DEX_OUTPUT_DIR` to change the destination, for example when testing an upstream change without rotating the daily builds.

- Use Node 24 with npm, JDK 17, Python 3.9 or newer, Git, Bash, curl, tar, unzip, flock and GNU coreutils. Set `JAVA_HOME` if the default `javac` uses another JDK.
- The SDK defaults to `$ANDROID_HOME`, then `$ANDROID_SDK_ROOT`, then `~/Android/Sdk`. SDK Manager installs missing packages alongside other versions. Review Android licenses if prompted. The build uses SDK Platform 36, Build Tools 36.0.0, NDK 27.1.12297006 and CMake 3.22.1. The project selects this NDK even when an older `ndk-bundle` exists.
- Allow time and disk space for the first build. Gradle downloads and compiles the native speech libraries. The build uses the mobile lockfile, applies the checked-in patches, uses the fallback fonts, and runs dependency, Android isolation, layout and native dictation checks. It bundles JavaScript with minification of Android bytecode disabled. Android extracts the native libraries at install time, which also supports ARM translation on compatible emulators.
- Daily builds reuse native outputs. After changing Expo plugins or updating upstream, run `bash build-dex.sh --clean` to reinstall the locked dependencies and regenerate `openwhispr-mobile/android/`. Keep edits in tracked source and config plugins. The generated directory is replaced by a clean build. Global Gradle caches and shared SDK packages remain in place.

## Install and roll back

The app and its accessibility service are named **OpenWhispr DeX**. This personal development build uses the Expo template's **shared debug certificate**. Its fingerprint is pinned to match the existing development installation. Anyone with the template can sign with that certificate. Only install builds you made or trust. Keep provider credentials out of the repository and enter them inside the app.

The package is `com.gizmolabs.openwhispr.dev`. It has its own data and permissions alongside the Play Store package. With ADB installed, check the device list, substitute the target serial and run

```bash
cd ~/Downloads/OpenWhispr-DeX
sha256sum --check SHA256SUMS
adb devices -l
adb -s SERIAL install -r OpenWhispr-DeX.apk
```

Install when dictation is idle. Android restarts the app during an update. Check that the bubble appears in an ordinary text field on DeX and that the window scales when moved between displays. If Android reports a signature or version conflict, stop and check the selected APK. Uninstalling erases the app's data.

After a second distinct build, `OpenWhispr-DeX-previous.apk` holds the prior output. To go back, use the same install command with that filename. Android can reject a lower version code, and a newer app may have changed its data format. Keep a separate known-good copy before testing major upgrades.

## Dictation on DeX

### Keyboard shortcut

Open **Settings → Bubble → Dictation shortcut**. Choose **Save** for **Ctrl + Alt + D**, or press your preferred combination on a physical keyboard and save it. The shortcut starts off. To change it or choose **Turn off**, open the same setting again.

Use Ctrl, Alt or Meta with a letter, digit or Space. You can add Shift. F1 through F12 also work on their own. Choose a combination that Android and your apps leave available.

With the bubble visible in an editor, press once to start recording and again to stop and insert. Holding the keys down counts as one press. You can also start with a tap and stop with the keyboard, or the reverse. Meeting recordings use their own controls.

The shortcut requires OpenWhispr’s accessibility service. With the shortcut enabled and the bubble visible, Android sends key events to this service. It compares them on the device and saves only the chosen shortcut. A match takes precedence over the editor’s own shortcut. Other keys pass through.

### Bubble and microphone

Long-press the bubble and select **Settings** to open OpenWhispr on the display where you pressed it. If its window was on the other display, Android moves that window. The bubble also requests its own display when opening the dictionary or a saved result. Android controls which displays accept activities.

On Android 13 and later the bubble also supports document editors such as Word and QuickEdit+ that draw a canvas and expose a keyboard connection. Place the cursor in an editable document. The bubble checks the input session and display before it inserts text. Read-only views and password fields stay excluded.

Choose the microphone at the top left of Home or under **Settings → Transcription → Microphone**. The choice is stored on this device and applies to the next dictation. Meetings still follow Android.

- **Phone microphone** is the initial setting. It requests the built-in mic even with a USB display attached.
- **USB microphone** requests the first connected USB input shown in the selector. If it is missing or Android routes to another input at startup, reconnect it or choose a different setting.
- **Android default** leaves input selection to Android. This can select the glasses when using a USB display.

Tap **Test microphone for 3 seconds** and speak. The test shows the routed device and checks its signal locally without writing a file or running a speech model. **Sound detected** means the peak reached the recording threshold. Try a short dictation in a blank note to check speech recognition and insertion.

## Clone on another machine

These commands reproduce the remote names used below and download just the mobile project and its build support.

```bash
git clone --origin fork --branch dex --filter=blob:none --sparse https://github.com/mbalduccini/openwhispr.git openwhispr-dex
cd openwhispr-dex
git sparse-checkout set openwhispr-mobile scripts src/helpers
git remote add -t android/beta origin https://github.com/OpenWhispr/openwhispr.git
git fetch origin
bash build-dex.sh
```

## Update from upstream

Start on a clean `dex` checkout. Fetch the Android release branch and inspect the new commits.

```bash
git switch dex
git fetch origin
git log --oneline HEAD..origin/android/beta
git merge origin/android/beta
bash build-dex.sh --clean
```

If a fix was merged upstream, keep the upstream implementation when resolving any overlap and check both DeX behaviors. Git retains the history of the original fix. There is no need to apply it again. Verify the APK, then use `git push fork dex`. Keep the PR branches separate while their reviews are active. For future contributions, branch from `origin/android/beta` and include only the changes intended for that PR.
