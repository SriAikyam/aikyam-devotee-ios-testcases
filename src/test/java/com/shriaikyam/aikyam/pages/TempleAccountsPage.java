package com.shriaikyam.aikyam.pages;

import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.Rectangle;
import org.openqa.selenium.WebElement;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The account switcher at the top of PriestSettingsView (app PR #710 / issue #658): the
 * personal account, then every temple the user can act as, from priest/me and
 * users/profiles. Rows carry `priest.settings.account.personal` and
 * `priest.settings.account.temple.<templeId>`.
 *
 * An account that can use temple accounts reaches this screen from the avatar
 * ({@link ProfilePage#openSettingsHub()}) instead of the devotee Settings sheet that
 * {@link SettingsPage#switchToAccountByName} drives.
 */
public class TempleAccountsPage extends BasePage {

    /** Present only while the session is on a temple account; BaseTest's guard uses it too. */
    public static final By TEMPLE_TAB = tabBarButton("tab.temple", "Temple");

    private static final String TEMPLE_ROW_PREFIX = "priest.settings.account.temple.";

    private final By personalRow = id("priest.settings.account.personal");
    private final By templeRows = AppiumBy.iOSNsPredicateString(
            "name BEGINSWITH " + predicateLiteral(TEMPLE_ROW_PREFIX));

    private final By ordersTab = tabBarButton("tab.orders", "Orders");
    private final By homeTab = tabBarButton("tab.home", "Home");
    private final By exploreTab = tabBarButton("tab.explore", "Explore");
    private final By musicTab = tabBarButton("tab.music", "Music");

    public TempleAccountsPage(IOSDriver driver) {
        super(driver);
    }

    public boolean isSwitcherVisible() {
        return isAnyVisible(personalRow);
    }

    /**
     * Temple ids of every temple row, in screen order. A SwiftUI row can pass its identifier
     * on to its children, so a match that lies inside another match with the same identifier
     * is the same row and is not counted again.
     */
    public List<String> templeRowIds() {
        List<WebElement> found = new ArrayList<>(driver.findElements(templeRows));
        found.sort(Comparator.comparingLong(e -> -area(e.getRect())));
        List<WebElement> rows = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (WebElement candidate : found) {
            String name = candidate.getAttribute("name");
            Rectangle rect = candidate.getRect();
            boolean insideKept = false;
            for (WebElement kept : rows) {
                if (name.equals(kept.getAttribute("name")) && contains(kept.getRect(), rect)) {
                    insideKept = true;
                    break;
                }
            }
            if (!insideKept) {
                rows.add(candidate);
            }
        }
        rows.sort(Comparator.comparingInt(e -> e.getRect().getY()));
        for (WebElement row : rows) {
            ids.add(row.getAttribute("name").substring(TEMPLE_ROW_PREFIX.length()));
        }
        return ids;
    }

    private static long area(Rectangle r) {
        return (long) r.getWidth() * r.getHeight();
    }

    private static boolean contains(Rectangle outer, Rectangle inner) {
        return inner.getX() >= outer.getX() && inner.getY() >= outer.getY()
                && inner.getX() + inner.getWidth() <= outer.getX() + outer.getWidth()
                && inner.getY() + inner.getHeight() <= outer.getY() + outer.getHeight();
    }

    public boolean isTempleListed(String templeName) {
        return scrollUntilVisible(3, templeRow(templeName));
    }

    /**
     * Switches to the temple and lands on its home. Tapping the row of the account that is
     * already active does nothing, so when the switcher is still showing afterwards, Back
     * returns to that temple's home.
     */
    public boolean switchToTemple(String templeName) {
        By row = templeRow(templeName);
        if (!(scrollUntilVisible(3, row) && tapFirstVisible(row))) {
            return false;
        }
        if (isAnyVisible(TEMPLE_TAB)) {
            return true;
        }
        if (isVisibleNow(personalRow)) {
            navigateBack();
        }
        return isAnyVisible(TEMPLE_TAB);
    }

    private By templeRow(String templeName) {
        return AppiumBy.iOSNsPredicateString("name BEGINSWITH " + predicateLiteral(TEMPLE_ROW_PREFIX)
                + " AND label CONTAINS " + predicateLiteral(templeName));
    }

    /** Like switchToTemple: tapping the already-active personal row does nothing, so Back
     * leaves the switcher for the devotee home. */
    public boolean switchToPersonal() {
        if (!(scrollBackUntilVisible(3, personalRow) && tapFirstVisible(personalRow))) {
            return false;
        }
        if (isVisibleNow(personalRow)) {
            navigateBack();
        }
        return true;
    }

    public boolean isTempleHomeShown() {
        return isAnyVisible(TEMPLE_TAB);
    }

    public void openTempleTab() {
        tapFirstVisible(TEMPLE_TAB);
    }

    public boolean isDevoteeHomeShown() {
        return isAnyVisible(homeTab) && isAnyVisible(exploreTab) && isAnyVisible(musicTab);
    }

    /** Waits for a tab bar (either account's) before deciding, so a bar that is briefly not
     * reported, e.g. mid-transition on the native iOS 26+ bar, does not read as "personal". */
    public boolean isOnTempleAccount() {
        isAnyVisible(TEMPLE_TAB, ordersTab, homeTab);
        return isVisibleNow(TEMPLE_TAB, ordersTab);
    }

    /** The temple home names the active temple in its header. */
    public boolean isTempleNameShown(String templeName) {
        return isAnyVisible(text(templeName), textContains(templeName));
    }
}
