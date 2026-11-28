# Local development

Use JDK 21, Android SDK 36 and the checked-in Gradle wrapper. Configure the SDK with Android Studio or set `ANDROID_HOME`. Install an Android Emulator image at API 33 for migration and lifecycle tests.

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest :app:lintDebug :app:lintRelease
adb devices -l
```

Select a disposable emulator before connected tests and verify generated debug BuildConfig has both backend flags disabled and empty credential fields. Use a local test account only when intentionally testing loopback.

The unsigned verification build uses `-Psprint.allowUnsignedRelease=true` and the isolated verification application identity. Production distribution requires a separate approved endpoint and signing certificate. [Local Supabase](self-hosting.md)

Use an API 33 Android Virtual Device for the [CI instrumentation selection](../.github/workflows/ci.yml). Verify the selected serial is the emulator before setting `ANDROID_SERIAL`. Lint covers both debug and release builds. Run `python3 scripts/security/verify_r8_configuration.py --artifacts` to exercise packaging gates and generate unsigned and disposable-signed verification APKs and bundles. These outputs use a separate application ID.
