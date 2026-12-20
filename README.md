# NASDAQ P&F Widget

Android home-screen widget that shows a 3-box point-and-figure chart of the NASDAQ Composite.

![Widget preview](app/src/main/res/drawable-nodpi/widget_picker_preview.png)

## Download

- [Download the APK](https://github.com/kymier14-sys/nasdaq-pnf-widget/releases/download/v1.0.0/nasdaq-pnf-widget-debug.apk)
- [Release page](https://github.com/kymier14-sys/nasdaq-pnf-widget/releases/tag/v1.0.0)

The APK is a debug build. It is not yet verified on a real device or launcher.

## Install

1. Open the APK link on your Android phone and download the file.
2. Open the file. If Android asks, allow installs from your browser.
3. Open the app once.
4. Add the "NASDAQ P&F" widget to your home screen.
5. Tap the refresh button on the widget to get the latest data. Tap the chart to open the full-screen view.

The phone needs an internet connection to get chart data.

## Build and test

Run `gradle testDebugUnitTest assembleDebug`, or `./gradlew testDebugUnitTest assembleDebug` once the Gradle wrapper JAR is present.

Data comes from the Yahoo Finance chart endpoint for `^IXIC`. This project is not affiliated with Yahoo or Nasdaq.
