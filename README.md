# MonetShift
> **DO NOT BUILD**, unstable. it will not brick your phone but will break systemui until restart, wait until v0.1.1 pls :p

Root-powered **Material You mode switcher** for PixelOS. Swap your wallpaper (home and/or lock) and your Monet palette together, with one tap, a Quick Settings tile, or a MacroDroid / Tasker / `adb` trigger.

> Built for **PixelOS rooted with KernelSU Next (Legacy)**. Requires Android 12+ (SDK 31).

## Features

- **Named modes** (`default`, `focus`, `night`, `custom`, plus your own), each storing:
  - home wallpaper and an optional separate lock-screen wallpaper
  - seed colour (`RRGGBB`) and Monet `theme_style` (`TONAL_SPOT`, `VIBRANT`, `EXPRESSIVE`, ...)
  - colour source: extracted from the wallpaper, or a forced preset
- **Anti-clobber ordering**: wallpaper first, a configurable delay (default 1500 ms), then the Material You override. Optional second overlay write to beat late SystemUI rewrites.
- **Merge-safe**: only the palette keys of `theme_customization_overlay_packages` are changed; fonts, icon packs and other keys are preserved.
- **One-tap rollback**: the current overlay and wallpaper files are snapshotted before a mode is applied.
- **Safe debugging**: dry-run / per-mode preview shows the exact commands without changing anything.
- **Root pre-flight**: checks `id`, SELinux mode, `settings` access and wallpaper path access, and reports problems in the UI.
- **Triggers**: in-app, Quick Settings tile (tap = next mode), broadcast, `am start`, `monetshift://apply/<mode>`.
- Material 3 UI with dynamic colour, so the app previews your active palette.

## Build

**Android Studio:** open the folder, let Gradle sync, then *Build > Build APK(s)*.

**Command line:**

```bash
gradle wrapper --gradle-version 8.9   # once, to generate the wrapper jar
./gradlew assembleDebug
```

**GitHub Actions:** push the repo; the `build-apk` workflow uploads `MonetShift-debug.apk` and `SHA256SUMS` as an artifact.

Output: `app/build/outputs/apk/debug/app-debug.apk`

## Install

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Open the app and approve the superuser request in the **KernelSU Next manager** (Superuser tab). The first pre-flight waits up to 30 s for that prompt.

## Usage

Create or edit modes in the app, then press **apply** (or **preview** for a dry run).

### Triggers

```bash
# apply a mode
adb shell am broadcast -n dev.celmaxx.monetshift/.ModeReceiver \
  -a dev.celmaxx.monetshift.action.APPLY_MODE --es mode night

# via activity
adb shell am start -n dev.celmaxx.monetshift/.ApplyModeActivity --es mode focus

# roll back
adb shell am broadcast -n dev.celmaxx.monetshift/.ModeReceiver \
  -a dev.celmaxx.monetshift.action.RESTORE
```

| Extra | Meaning |
|---|---|
| `--es mode <name>` | mode id/name, `next` (cycle) or `restore` |
| `--ez dry true` | dry run |
| `--el delay_ms 2000` | override the wallpaper-to-overlay delay |
| `--es token <secret>` | required if you set a token in the app |

## Verify the applied state

```bash
adb shell su -c "settings get secure theme_customization_overlay_packages"
adb shell su -c "ls -l /data/system/users/0 | grep wallpaper"
adb shell su -c "dumpsys wallpaper | head -40"
adb logcat -s ThemeOverlayController MonetShift
```

## Notes

- Wallpapers are set with `WallpaperManager` (no root needed); root is used for settings writes and for backing up the current wallpaper file.
- Live wallpapers cannot be snapshotted as files; rollback restores static images and the overlay.
- Keys and style names follow AOSP. ROM-specific builds may differ, so check the output of the first command above on your device.
- "Restart SystemUI" is optional and disruptive; it is off by default.

## Verify your download

```bash
sha256sum -c SHA256SUMS
```

## Disclaimer

This app writes to secure system settings as root. Use at your own risk; take a backup first (the app does this automatically unless you disable it).

## License

Apache License 2.0, see [LICENSE](LICENSE).

## Credits

Made by **celmaxx**, [github.com/celmaxxx](https://github.com/celmaxxx).
