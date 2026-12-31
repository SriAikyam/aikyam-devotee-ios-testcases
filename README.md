# Aikyam Devotee iOS - Appium Test Cases

Automated UI tests for the Aikyam devotee iOS app (Java 17, JUnit 4, Gradle, Appium 3 with the
XCUITest driver).

This suite is a port of the Android suite in
[aikyam-devotee-android-testcases](https://github.com/SriAikyam/aikyam-devotee-android-testcases)
(`main`, only verified-passing tests). The test classes and page-object APIs are the same;
the page objects locate iOS elements, mostly through `accessibilityIdentifier`s set in the
SwiftUI views (`<screen>.<element>`, e.g. `tab.home`, `feed.post.like`).

## Requirements

- macOS with Xcode and an iOS simulator (default: `iPhone 17 Pro`)
- JDK 17+
- Appium 3.x with the XCUITest driver (`appium driver install xcuitest`), default
  `http://127.0.0.1:4723`
- AppleSimulatorUtils (`brew tap wix/brew && brew install applesimutils`) for the push
  notification cases: the app only asks for notification permission after a follow or a
  post, so `NotificationJourneyTest` grants it through `mobile: setPermission`
- The **Dev-Debug** build (`AikyamDevotee-Dev` scheme, bundle `com.shriaikyam.ikyam.dev`)
  installed on the simulator and already logged in. Never run against the prod bundle.

## Build and install the app (from the repo root, on latest `main`)

```bash
xcodebuild -project AikyamDevotee.xcodeproj -scheme AikyamDevotee-Dev \
  -configuration Dev-Debug -destination 'platform=iOS Simulator,name=iPhone 17 Pro' \
  -derivedDataPath build/DerivedData build
xcrun simctl boot "iPhone 17 Pro"; open -a Simulator
xcrun simctl install booted "build/DerivedData/Build/Products/Dev-Debug-iphonesimulator/Aikyam Devotee.app"
```

Log in once on the simulator with the test account; tests never log in themselves.

## Run

```bash
cd AppiumTests
./gradlew p0Smoke -Dappium.udid=<simulator-udid>   # smoke suite
./gradlew test    -Dappium.udid=<simulator-udid>   # every test
```

Optional properties: `appium.serverUrl`, `appium.bundleId`, `appium.deviceName`,
`appium.platformVersion`, `appium.worker`, `appium.wdaLocalPort` (give each booted
simulator its own WebDriverAgent port when two runs share a Mac).

`-Dappium.templeAccount` names the temple the test account can switch to (default
"Chennakesava Temple", see `utils/TestData`).

The page objects find elements by accessibility identifier, so run against an app build from
iOS `main` that includes aikyam-devotee-ios#947, which added them.

The deep-link and notification suites additionally need the `header.account` identifier on the
tab-header avatar (iOS commit `779bde1b`). It is id-only, with no label fallback, because the
avatar has no stable English label to match on — so account switching, the Priest switch-back,
and `BaseTest`'s safety net all require a build at or past that commit.

Cases that need a dev-catalogue entity id are skipped (with the reason) until it is supplied:
`-Dtestdata.postId=`, `-Dtestdata.userId=`, `-Dtestdata.musicTrackId=`,
`-Dtestdata.musicAlbumId=`, `-Dtestdata.eventId=` (see `data/TestData.java` for how to find one).
TC268 also needs `-Dtestdata.liveStreamId=`: a YouTube video id that is live at run time.

Read the verdict from the JUnit XML in `build/test-results/<task>/`. Failure screenshots and
page sources are saved to `build/test-results/diagnostics/<TestClass>/`.

## Home screen tests

```bash
./gradlew test --tests '*HomeScreenTest' -Dappium.udid=<udid>
```

`HomeScreenTest` covers every card on Home. TC4001 to TC4132 are cases TC-001 to TC-132 of the iOS Home QA report; the
missing numbers are cases that failed, were blocked or were skipped there. TC4041 to TC4049 are not in the report: they
cover the Sankalpa card from aikyam-devotee-ios#1059, and need an account with a sankalpa. All of them need the app in
English. The checks on Panchang times and picked areas need the phone's location to be in Bengaluru, and are skipped
elsewhere.

## Conventions

- Add an `.accessibilityIdentifier` in the SwiftUI view rather than matching on visible text;
  labels are localized (English, Kannada, Hindi, Tamil, Telugu).
- Every test asserts a real outcome and undoes any account change it makes.
- No credentials in git: `AIKYAM_TEST_PHONE`, `AIKYAM_TEST_OTP`, `BROWSERSTACK_USERNAME`,
  `BROWSERSTACK_ACCESS_KEY` come from the environment.
- Do not add `@Ignore` or loosen an assertion to get a green run.
