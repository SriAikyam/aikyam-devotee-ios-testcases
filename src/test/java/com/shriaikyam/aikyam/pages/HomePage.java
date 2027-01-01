package com.shriaikyam.aikyam.pages;

import com.shriaikyam.aikyam.utils.WaitUtils;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import java.time.Duration;
import java.util.List;

public class HomePage extends BasePage {

    // AikyamCustomTabBar buttons carry locale-independent identifiers (set in
    // MainTabView.tabBarItems); their labels are localized.
    private final By homeBottomNav = idOrLabel("tab.home", "Home");
    // iOS has no Sevas tab: Book Seva is on hold on both platforms. Kept so the
    // on-hold API matches Android; nothing in the active suite asserts it is visible.
    private final By sevasBottomNav = idOrLabel("tab.sevas", "Sevas");
    private final By exploreBottomNav = idOrLabel("tab.explore", "Explore");
    private final By musicBottomNav = idOrLabel("tab.music", "Music");
    private final By feedBottomNav = idOrLabel("tab.feed", "Feed");
    // Apps is no longer a bottom tab: the Home header's grid button opens it as an
    // overlay on the Home tab (HomeDeityHeader "home.apps"; close is "apps.back").
    private final By appsButton = idOrLabel("home.apps", "Apps");

    public HomePage(IOSDriver driver) {
        super(driver);
    }

    /** Confirmed live: the "Home" bottom-nav label is visible on every tab's own
     * screen (it's part of the persistent bottom bar), so waiting for it alone never
     * proves we're actually ON the Home tab - a prior test leaving the app on Explore/
     * Music/Sevas/Apps would satisfy this wait just as well, silently stranding every
     * later test that assumes a fresh Home starting point (confirmed live: this
     * exact scenario made a tab-switch test land on the wrong destination). Actively
     * tap Home rather than just waiting for the bar to exist - re-tapping an
     * already-active Home tab is a harmless no-op/scroll-to-top, matching the same
     * "reselect" convention used elsewhere in this app. */
    public void waitUntilLoaded() {
        WaitUtils.waitForVisibility(driver, homeBottomNav, DEFAULT_TIMEOUT);
        tapHomeTab();
    }

    public boolean isHomeBottomNavigationVisible() {
        return bottomNavigationLocators().stream()
                .allMatch(locator -> WaitUtils.isVisible(driver, locator, DEFAULT_TIMEOUT));
    }

    public boolean isHomeTabVisible() {
        return isVisible(homeBottomNav);
    }

    public boolean isExploreTabVisible() {
        return isVisible(exploreBottomNav);
    }

    public boolean isMusicTabVisible() {
        return isVisible(musicBottomNav);
    }

    public boolean isSevasTabVisible() {
        return isVisible(sevasBottomNav);
    }

    public boolean isFeedTabVisible() {
        return isVisible(feedBottomNav);
    }

    public boolean isAppsTabVisible() {
        return isVisible(appsButton);
    }

    public void tapHomeTab() {
        tap(homeBottomNav);
    }

    public void tapExploreTab() {
        tap(exploreBottomNav);
    }

    public void tapMusicTab() {
        tap(musicBottomNav);
    }

    public void tapSevasTab() {
        tap(sevasBottomNav);
    }

    public void tapFeedTab() {
        tap(feedBottomNav);
    }

    /** Opens Apps from the Home header. The button only exists on the Home tab, so
     * select Home first (a no-op when already there). */
    public void tapAppsTab() {
        tapHomeTab();
        // The header exists twice (a pinned copy and the scrolling one): click the displayed one, and when
        // XCUITest reports neither as displayed (it does once a Music screen has been up), the last one.
        new org.openqa.selenium.support.ui.WebDriverWait(driver, DEFAULT_TIMEOUT)
                .until(org.openqa.selenium.support.ui.ExpectedConditions.presenceOfElementLocated(appsButton));
        java.util.List<org.openqa.selenium.WebElement> all = driver.findElements(appsButton);
        all.stream().filter(org.openqa.selenium.WebElement::isDisplayed).findFirst()
                .orElse(all.get(all.size() - 1)).click();
    }

    public int visibleBottomNavigationItemCount() {
        int visibleCount = 0;
        for (By locator : bottomNavigationLocators()) {
            if (isVisible(locator)) {
                visibleCount++;
            }
        }
        return visibleCount;
    }

    public boolean hasNonBlankPageSource() {
        String pageSource = driver.getPageSource();
        return pageSource != null && !pageSource.isBlank();
    }

    // The devotee bar today is Home, Feed, Explore, Music (MainTabView.barTabIds).
    // sevasBottomNav stays defined above for whenever Book Seva returns but is excluded.
    private List<By> bottomNavigationLocators() {
        return List.of(
                homeBottomNav,
                feedBottomNav,
                exploreBottomNav,
                musicBottomNav
        );
    }

    private boolean isVisible(By locator) {
        return WaitUtils.isVisible(driver, locator, DEFAULT_TIMEOUT);
    }

    private void tap(By locator) {
        ensureBottomNavigationReachable();
        WaitUtils.waitForVisibility(driver, locator, DEFAULT_TIMEOUT).click();
        WaitUtils.waitForVisibility(driver, homeBottomNav, DEFAULT_TIMEOUT);
    }

    /** A prior test failing mid-flow can leave the app on a screen with no bottom nav
     * at all (a detail screen, a dialog, a bottom sheet) - without this, the tap()
     * below throws a raw TimeoutException on the target tab locator that looks like a
     * broken locator rather than leftover state from an earlier test. Back out a few
     * times first; each check uses a short timeout so a genuinely broken app doesn't
     * stall the whole retry loop for minutes. */
    private void ensureBottomNavigationReachable() {
        Duration shortCheck = Duration.ofSeconds(2);
        for (int attempt = 0; attempt < 6 && !WaitUtils.isVisible(driver, homeBottomNav, shortCheck); attempt++) {
            try {
                navigateBack();
            } catch (RuntimeException ignored) {
                break;
            }
        }
    }
}
