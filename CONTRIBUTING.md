# Contributing to CastBay Launcher

Thanks for helping improve CastBay Launcher. Please use English for issue and pull request descriptions so contributors can follow the discussion. The Chinese README is available in [`README.zh.md`](README.zh.md).

## Before opening an issue

- Search existing issues for the same problem or proposal.
- For device-specific behavior, use the Device support issue form and include the TV model, Android version, app version, steps, and diagnostics where possible.
- Review diagnostic output before posting. Remove passwords, account details, IP addresses, and other personal information.

## Before opening a pull request

- Open or link an issue for changes that affect behavior or user-facing text.
- Keep each pull request focused and explain the problem, the change, and how you verified it.
- Do not include credentials, private service URLs, personal data, generated build outputs, signing files, or contents from the local `local/` directory.
- Preserve the upstream Aerial license and attribution. Clearly identify any new third-party assets or dependencies and their licenses.
- Avoid changing upstream code when an existing extension point or independent module can solve the problem.

## Build and checks

Use JDK 17, the Android SDK and NDK required by the Gradle build, and the checked-in Gradle wrapper.

```bash
./gradlew assembleDebug
```

For a release build, local signing configuration is required:

```bash
./gradlew assembleRelease testReleaseUnitTest -x lintVitalAnalyzeRelease
```

Do not commit signing configuration or APK outputs. Pull requests are checked by GitHub Actions; wait for the applicable checks to pass before merging.

## User-facing text

Keep UI strings in Android string resources and update the supported English, Chinese, Russian, Ukrainian, and Kazakh translations together. Keep placeholders consistent across locales. The phone settings page uses its `KEYS` and `TEXTS` tables for localized text.

## License

By contributing, you agree that your contribution is distributed under the repository's MIT License. Keep existing copyright and attribution notices intact.
