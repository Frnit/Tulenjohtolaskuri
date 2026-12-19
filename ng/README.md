# NG Android/Capacitor shell

This is an isolated, generic offline hello screen for validating a local
Android/Capacitor build. It does not import or call the published TJ-Laskuri
PWA and does not contain camera, location, sensor, coordinate, targeting or
range behavior.

## Local toolchain

The reproducible toolchain location is `F:\AI\Git\android-tools`:

- Android Studio portable zip extracted under `studio/android-studio`;
- Microsoft OpenJDK 21 under `jdk21/jdk-21.0.13.1+2` (used for Gradle; the
  Android Studio JBR 25 remains available for the IDE);
- Android command-line tools under `sdk/cmdline-tools/latest`;
- SDK user/config state under `user-home`;
- Gradle wrapper cache under `gradle-home`.

No global PATH, JAVA_HOME, Android SDK setting or Android Studio user profile
is modified. Run `pnpm android:setup` from this folder to set process-local
variables and verify the tools.

## License-gated setup

The Android SDK package installation is deliberately not automatic. Review and
accept Google's terms yourself, then run the interactive command below. This
script never supplies license answers:

```powershell
cd F:\AI\Git\Tulenjohtolaskuri\ng
pnpm install
pnpm android:setup
pnpm android:install-sdk
```

That one interactive command installs only the packages needed by this
starter: `platform-tools`, `platforms;android-37.0` and `build-tools;36.0.0`.
It does not supply answers to any license prompt.

The Android project and standard Gradle wrapper are included in this starter.
Sync the checked-in project and build the generic debug shell:

```powershell
pnpm cap:sync
pnpm android:build
```

The generated `android/gradlew.bat` is the project-local Gradle entry point;
the build script does not require a global Gradle installation. The debug APK,
when the SDK packages are installed, is under
`android/app/build/outputs/apk/debug/` and remains ignored.
