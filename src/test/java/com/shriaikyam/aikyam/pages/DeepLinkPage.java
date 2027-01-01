package com.shriaikyam.aikyam.pages;

import io.appium.java_client.AppiumBy;
import io.appium.java_client.appmanagement.ApplicationState;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.TimeoutException;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fires deep links at the DEV app only and reads the screen they land on. */
public class DeepLinkPage extends BasePage {

    /** Dev-Debug bundle only. The deep link is routed to this bundle explicitly, so it can
     * never open the prod app even when both are installed on the simulator. */
    public static final String DEV_BUNDLE_ID = System.getProperty("appium.bundleId", "com.shriaikyam.ikyam.dev");
    private static final Pattern SHORT_LINK = Pattern.compile("https://\\S+/p/[A-Za-z0-9_-]+");

    public DeepLinkPage(IOSDriver driver) {
        super(driver);
    }

    /** The simulator cannot verify universal links, so https share links are fired as the
     * equivalent aikyam:// URL, which ShareLinkRouter routes identically.
     *
     * `mobile: deepLink` works on simulators and physical devices alike. It is not wrapped:
     * a rejected command (dead session, unsupported driver) must fail the test with its real
     * cause instead of falling back and reporting success. void, not boolean: a successful
     * dispatch says nothing about WHERE the link routed, so there is no meaningful pass/fail to
     * return - the caller's own assertions check the destination. */
    public void fire(String url) {
        String link = url.replaceFirst("^https?://[^/]+/", "aikyam://");
        driver.executeScript("mobile: deepLink", Map.of("url", link, "bundleId", DEV_BUNDLE_ID));
    }

    /** Dev bundle only; app data (and so the login) is kept. */
    public boolean forceStopApp() {
        try {
            return driver.terminateApp(DEV_BUNDLE_ID);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Reads the link from the DEBUG-only share.link probe on the share sheet, or null. */
    public String readLinkFromShareSheet() {
        try {
            WebElement el = new WebDriverWait(driver, SHORT_TIMEOUT).ignoring(StaleElementReferenceException.class)
                    .until(d -> d.findElements(id("share.link")).stream().findFirst().orElse(null));
            Matcher m = SHORT_LINK.matcher(el.getAttribute("label"));
            return m.find() ? m.group() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** UIActivityViewController's close control; falls back to swiping the sheet down. */
    public boolean closeShareSheet() {
        try {
            navigateBack();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean waitForText(String text, Duration timeout) {
        return waitFor(textContains(text), timeout);
    }

    public boolean waitFor(By locator, Duration timeout) {
        try {
            return new WebDriverWait(driver, timeout).ignoring(StaleElementReferenceException.class)
                    .until(d -> d.findElements(locator).stream().anyMatch(WebElement::isDisplayed));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Present with a non-empty frame inside the window. For elements the driver reports as not
     * displayed although they are on screen (an id on a SwiftUI wrapper, e.g. apps.card.*). */
    public boolean waitOnScreen(By locator, Duration timeout) {
        int height = driver.manage().window().getSize().getHeight();
        return poll(() -> driver.findElements(locator).stream().anyMatch(e -> {
            org.openqa.selenium.Rectangle r = e.getRect();
            return r.getWidth() > 0 && r.getHeight() > 0 && r.getY() >= 0 && r.getY() < height;
        }), timeout);
    }

    public boolean isShown(By locator) {
        return waitFor(locator, Duration.ofSeconds(2));
    }

    public By byText(String t) {
        return text(t);
    }

    public By byContainsText(String t) {
        return textContains(t);
    }

    public By byDesc(String d) {
        return accessibilityId(d);
    }

    /** First visible text starting with "@" (a profile handle), or null. */
    public String firstHandle() {
        try {
            return new WebDriverWait(driver, SHORT_TIMEOUT).ignoring(StaleElementReferenceException.class)
                    .until(d -> d.findElements(By.className("XCUIElementTypeStaticText")).stream()
                            .filter(WebElement::isDisplayed).map(e -> e.getAttribute("label"))
                            .filter(t -> t != null && t.startsWith("@")).findFirst().orElse(null));
        } catch (RuntimeException e) {
            return null;
        }
    }

    // -------------------------------------------------------------------------
    // Destination probes. Each matches the identifier when the build has one and otherwise
    // what iOS main renders (English copy, as for idOrLabel - see BasePage).
    // -------------------------------------------------------------------------

    /** DevoteeOrdersHistoryView's navigation title (the bar exposes it as its name). */
    public static final String ORDER_HISTORY_TITLE = "Order History";

    private static final Map<String, String> TAB_LABELS = Map.of(
            "tab.home", "Home", "tab.explore", "Explore", "tab.music", "Music",
            "tab.events", "Events", "tab.apps", "Apps", "tab.temple", "Temple", "tab.orders", "Orders",
            "tab.feed", "Feed");

    /** The tab button - custom bar or iOS 26's native one - carries the selected trait, which
     * XCUITest reports as selected=true. A single read, no wait: as cheap for a negative check
     * as for a positive one. */
    public boolean isTabSelected(String tabId) {
        return driver.findElements(tabBarButton(tabId, TAB_LABELS.get(tabId))).stream()
                .anyMatch(e -> "true".equals(e.getAttribute("selected")));
    }

    /** Events is no longer a tab: its link selects Explore with the Events section open. */
    public boolean isEventsSectionSelected() {
        return isTabSelected("tab.explore") && driver.findElements(AppiumBy.accessibilityId("explore.tab.events")).stream()
                .anyMatch(e -> "true".equals(e.getAttribute("selected")));
    }

    public boolean waitForEventsSection(Duration timeout) {
        return poll(this::isEventsSectionSelected, timeout);
    }

    public boolean waitForTabSelected(String tabId, Duration timeout) {
        return poll(() -> isTabSelected(tabId), timeout);
    }

    public boolean isBackShownNow() {
        // The iOS back button carries name="chevron.left" and label="Back"; match by label.
        // The Explore tab's own search bar carries a Back (common.back) that closes the in-tab search;
        // it is part of the tab root, not a pushed screen.
        if (isTabSelected("tab.explore")) {
            return isDisplayedNow(driver, AppiumBy.iOSNsPredicateString("label == 'Back' AND name != 'common.back'"));
        }
        return isDisplayedNow(driver, byText("Back"));
    }

    /** Polls until the Back button (label="Back") is gone, or the timeout elapses. */
    public boolean waitForBackGone(Duration timeout) {
        try {
            return new WebDriverWait(driver, timeout).ignoring(StaleElementReferenceException.class)
                    .until(d -> d.findElements(byText("Back")).stream().noneMatch(WebElement::isDisplayed));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** All Posts is the strip's first column; @Before starts every case from it. */
    public void selectAllPosts() {
        tapFirstVisible(idOrLabel("feed.filter.allPosts", "All Posts"));
    }

    /** The post feed: since the Home redesign (iOS #948) it is its own Feed tab. */
    public boolean isFeedShown(Duration timeout) {
        return waitFor(idOrLabel("feed.filter.allPosts", "All Posts"), timeout) && isTabSelected("tab.feed");
    }

    /** The redesigned Home (Panchang card, Mantra section): Home selected, its header's Apps button shown. */
    public boolean isHomeShown(Duration timeout) {
        return waitFor(AppiumBy.accessibilityId("home.apps"), timeout) && isTabSelected("tab.home");
    }

    public void openFeed() {
        tapFirstVisible(idOrLabel("tab.feed", "Feed"));
    }

    /** SmoothFeedView's Live mode: its filter row ("LIVE NOW") or, with nothing live, the
     * empty state. Neither exists in All Posts, so this is what a Live-tab route changes.
     * "LIVE NOW" can be clipped off-screen in the horizontal scroll view (visible=false), so
     * this checks that it is in the tree, not that it is displayed. A "LIVE" badge is NOT
     * accepted: All Posts can show one on a live card, so it doesn't prove the Live tab. */
    public boolean isLiveFeedShown(Duration timeout) {
        By liveMode = AppiumBy.iOSNsPredicateString("label == 'LIVE NOW' OR label == 'No live events'");
        return poll(() -> !driver.findElements(liveMode).isEmpty(), timeout);
    }

    /** PostDetailView's error state - 404 reads "no longer available", other failures
     * "Failed to load post". */
    public boolean isPostErrorShown(Duration timeout) {
        return waitFor(AppiumBy.iOSNsPredicateString("name == 'postDetail.error'"
                + " OR label == 'This post is no longer available' OR label == 'Failed to load post'"), timeout);
    }

    /** YoutubeLivePlayerView: the YouTube embed (a web view) under a floating Back button. Post
     * detail has no web view and a mini-app has no native Back, so the pair is the player. */
    public boolean isLivePlayerShown(Duration timeout) {
        By webView = AppiumBy.iOSClassChain("**/XCUIElementTypeWebView");
        By backByLabel = byText("Back");
        return poll(() -> isDisplayedNow(driver, id("livePlayer.screen"))
                || (isDisplayedNow(driver, webView) && isDisplayedNow(driver, backByLabel)), timeout);
    }

    /** A bundled mini-app's web view, recognised by its page: the web view (or, in the current
     * build, the page's root element inside it) takes the document title (<title>Panchang</title>),
     * or the page renders its name. */
    public boolean isMiniAppShown(String title, Duration timeout) {
        return isMiniAppShown(timeout, title);
    }

    /** As {@link #isMiniAppShown(String, Duration)}, for any of several names - e.g. Stotragalu,
     * whose JavaScript retitles the page in Kannada ("ಸ್ತೋತ್ರಗಳು") after mount. */
    public boolean isMiniAppShown(Duration timeout, String... titles) {
        List<By> marks = new ArrayList<>();
        for (String title : titles) {
            String t = predicateLiteral(title);
            marks.add(AppiumBy.iOSNsPredicateString("type == 'XCUIElementTypeWebView' AND label == " + t));
            marks.add(AppiumBy.iOSClassChain("**/XCUIElementTypeWebView/**/XCUIElementTypeOther[`label == " + t + "`]"));
            marks.add(AppiumBy.iOSClassChain(
                    "**/XCUIElementTypeWebView/**/XCUIElementTypeStaticText[`label CONTAINS " + t + "`]"));
        }
        return poll(() -> marks.stream().anyMatch(m -> isDisplayedNow(driver, m)), timeout);
    }

    private boolean poll(java.util.function.BooleanSupplier condition, Duration timeout) {
        try {
            return new WebDriverWait(driver, timeout).ignoring(StaleElementReferenceException.class)
                    .until(d -> condition.getAsBoolean());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** A link the router rejects leaves no signal of its own, and checking the screen right
     * after firing passes before the app has even processed it. So "nothing happened" is
     * asserted over a window: for all of it {@code tabId} stays selected and nothing is pushed. */
    public boolean staysOnTab(String tabId, Duration window) {
        // Wait for the opposite - the tab lost or a screen pushed - polling a few times a second;
        // the window running out without it is the pass.
        try {
            new WebDriverWait(driver, window, Duration.ofMillis(250))
                    .ignoring(StaleElementReferenceException.class)
                    .until(d -> !isTabSelected(tabId) || isBackShownNow());
            return false;
        } catch (TimeoutException e) {
            return true;
        }
    }

    public boolean staysOnFeed(Duration window) {
        return staysOnTab("tab.feed", window) && isFeedShown(SHORT_TIMEOUT);
    }

    // -------------------------------------------------------------------------
    // Push notifications (simulator only - `xcrun simctl push`)
    // -------------------------------------------------------------------------

    private static final String NOTIFICATION_TITLE = "Aikyam";
    private static final Duration BANNER_TIMEOUT = Duration.ofSeconds(10);

    /** The app asks for notification permission contextually (after a follow or a post), not at
     * login - so a fresh simulator never shows a banner. Grants it to the dev bundle up front.
     * This restarts SpringBoard, which takes WebDriverAgent down: the caller must restartDriver()
     * and rebuild its page objects after. */
    public void allowNotifications() {
        try {
            driver.executeScript("mobile: setPermission", Map.of(
                    "bundleId", DEV_BUNDLE_ID, "access", Map.of("notifications", "yes")));
        } catch (RuntimeException e) {
            System.out.println("[notifications] could not grant permission: " + e.getMessage());
        }
    }

    /** Backgrounds the app, pushes {@code payload} with {@code body} as the alert text, and
     * taps the banner. {@code body} gets a unique suffix so the tap can never hit a banner
     * left over from an earlier test. False when the banner never appeared. */
    public boolean notifyAndTap(String body, Map<String, Object> payload) {
        String unique = body + " " + Long.toString(System.nanoTime(), 36);
        return sendAppToBackground()
                && pushNotification(unique, payload)
                && tapNotificationBanner(unique, BANNER_TIMEOUT);
    }

    /** Ordered payload map from key/value pairs. */
    public static Map<String, Object> payload(Object... keyValuePairs) {
        if (keyValuePairs.length % 2 != 0) {
            throw new IllegalArgumentException("payload needs key/value pairs");
        }
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValuePairs.length; i += 2) {
            map.put((String) keyValuePairs[i], keyValuePairs[i + 1]);
        }
        return map;
    }

    /** Home button, then waits until the OS reports the app is no longer in the foreground -
     * a banner only shows once it is. */
    private boolean sendAppToBackground() {
        driver.executeScript("mobile: pressButton", Map.of("name", "home"));
        try {
            return new WebDriverWait(driver, SHORT_TIMEOUT).until(
                    d -> driver.queryAppState(DEV_BUNDLE_ID) != ApplicationState.RUNNING_IN_FOREGROUND);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** {@code xcrun simctl push} with the APNS JSON written to a temp file. Payload keys sit at
     * the top level next to {@code aps}, where NotificationHandler.extractRoutingPayload reads them. */
    private boolean pushNotification(String body, Map<String, Object> payload) {
        StringBuilder json = new StringBuilder("{\"aps\":{\"alert\":{\"title\":")
                .append(jsonString(NOTIFICATION_TITLE)).append(",\"body\":").append(jsonString(body))
                .append("},\"sound\":\"default\"}");
        payload.forEach((k, v) -> json.append(',').append(jsonString(k)).append(':')
                .append(v instanceof String ? jsonString((String) v) : String.valueOf(v)));
        json.append('}');

        Path tmp = null;
        try {
            tmp = Files.createTempFile("aikyam-notif-", ".json");
            Files.writeString(tmp, json.toString());
            String udid = System.getProperty("appium.udid", "booted");
            Process p = new ProcessBuilder("xcrun", "simctl", "push", udid, DEV_BUNDLE_ID, tmp.toString())
                    .redirectErrorStream(true).start();
            String output = new String(p.getInputStream().readAllBytes());
            int exit = p.waitFor();
            if (exit != 0) {
                // Without this a failed push surfaces only as "banner never appeared" much later.
                System.err.println("[DeepLinkPage] `simctl push` failed (exit " + exit + "): " + output.trim());
            }
            return exit == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } finally {
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // A leftover temp file is harmless.
                }
            }
        }
    }

    /** SpringBoard renders the banner; with the app backgrounded the driver queries the active
     * app (SpringBoard), so the banner is reachable by its text. No coordinate fallback: a
     * blind tap would report success for a banner that never appeared. */
    private boolean tapNotificationBanner(String text, Duration timeout) {
        By banner = AppiumBy.iOSNsPredicateString("label CONTAINS " + predicateLiteral(text));
        try {
            return new WebDriverWait(driver, timeout).ignoring(StaleElementReferenceException.class)
                    .until(d -> {
                        WebElement el = d.findElements(banner).stream()
                                .filter(WebElement::isDisplayed).findFirst().orElse(null);
                        if (el == null) {
                            return false;
                        }
                        el.click();
                        return true;
                    });
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static String jsonString(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** Backs out of anything left open and ends on the Home tab. */
    public void returnToFeed() {
        for (int i = 0; i < 6; i++) {
            if (isFeedShown(Duration.ofSeconds(1))) {
                return;
            }
            if (isShown(idOrLabel("tab.feed", "Feed"))) {
                openFeed();
                if (isFeedShown(Duration.ofSeconds(3))) {
                    return;
                }
            } else {
                try {
                    navigateBack();
                } catch (RuntimeException ignored) {
                    return;
                }
            }
        }
    }
}
