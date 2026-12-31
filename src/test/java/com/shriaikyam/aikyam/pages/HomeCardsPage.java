package com.shriaikyam.aikyam.pages;

import com.shriaikyam.aikyam.utils.WaitUtils;
import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import java.util.List;
import java.util.Map;

/** The cards on the Home tab. English labels: the cards carry no accessibilityIdentifiers yet. */
public class HomeCardsPage extends BasePage {

    private static final By HOME_TAB = idOrLabel("tab.home", "Home");
    private static final By HEADING_DATE = predicate("type == 'XCUIElementTypeStaticText' AND label MATCHES "
            + "'^(MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY|SUNDAY), [A-Z]{3,} [0-9]{1,2}$'");
    private static final By DIRECTIONS = predicate("type == 'XCUIElementTypeButton' AND label BEGINSWITH 'Directions to '");
    private static final By TEMPLES_SEE_ALL = button("See all ›");
    private static final By SOUND = predicate("type == 'XCUIElementTypeButton' AND label IN {'Mute', 'Unmute'} AND visible == 1");
    private static final By STREAK = predicate("type == 'XCUIElementTypeButton' AND label CONTAINS 'day streak'");
    private static final By TODAYS_SANKALPA = predicate("(type == 'XCUIElementTypeButton' AND label IN {'Recite', 'Start my Sankalpa'}) "
            + "OR (type == 'XCUIElementTypeStaticText' AND label == 'Offered today')");

    public HomeCardsPage(IOSDriver driver) {
        super(driver);
    }

    private static By predicate(String predicate) {
        return AppiumBy.iOSNsPredicateString(predicate);
    }

    private static By button(String label) {
        return predicate("type == 'XCUIElementTypeButton' AND label == '" + label + "'");
    }

    private static By title(String text) {
        return predicate("type == 'XCUIElementTypeStaticText' AND label == '" + text + "'");
    }

    /** Home's cards are all built at once, so a card below the fold is in the tree before it is scrolled to. */
    public boolean hasCard(String title) {
        return waitUntil(() -> !driver.findElements(title(title)).isEmpty());
    }

    public int retryButtons() {
        return driver.findElements(button("Retry")).size();
    }

    public String headingDate() {
        return WaitUtils.waitForVisibility(driver, HEADING_DATE, DEFAULT_TIMEOUT).getAttribute("label");
    }

    public void tapPanchangDay(String day) {
        WaitUtils.waitForVisibility(driver, button(day), DEFAULT_TIMEOUT).click();
    }

    public boolean headingDateIs(String date) {
        return waitUntil(() -> date.equals(headingDate()));
    }

    public int temples() {
        waitUntil(() -> !driver.findElements(DIRECTIONS).isEmpty());
        return driver.findElements(DIRECTIONS).size();
    }

    public void openTemplesSeeAll() {
        bringIntoView(TEMPLES_SEE_ALL).click();
    }

    /** Turns the sound on for the Popular videos preview that is playing. */
    public void unmutePopularVideo() {
        bringIntoView(title("Popular videos"));
        WebElement sound = WaitUtils.waitForVisibility(driver, SOUND, DEFAULT_TIMEOUT);
        if ("Unmute".equals(sound.getAttribute("label"))) {
            sound.click();
        }
        soundIsOn();
    }

    public void mute() {
        List<WebElement> on = driver.findElements(button("Mute"));
        if (!on.isEmpty()) {
            on.get(0).click();
        }
    }

    public boolean soundIsOn() {
        return waitUntil(() -> driver.findElements(SOUND).stream().anyMatch(e -> "Mute".equals(e.getAttribute("label"))));
    }

    public void swipeToNextVideo() {
        int y = driver.findElement(SOUND).getLocation().getY() + 130;
        int width = driver.manage().window().getSize().getWidth();
        drag(width * 85 / 100, y, width * 30 / 100, y);
    }

    public boolean showsTodaysSankalpaOrIntro() {
        return waitUntil(() -> !driver.findElements(TODAYS_SANKALPA).isEmpty());
    }

    public boolean hasStreak() {
        return !driver.findElements(STREAK).isEmpty();
    }

    public void openStreak() {
        bringIntoView(STREAK).click();
    }

    public boolean isTrackerOpen() {
        return WaitUtils.isVisible(driver, predicate("label == 'Sankalpa Tracker'"), DEFAULT_TIMEOUT);
    }

    /** Back on Home at the card it was left from. Visible, not just in the tree: Home stays there under other screens. */
    public boolean isShowingCard(String title) {
        return WaitUtils.isVisible(driver,
                predicate("type == 'XCUIElementTypeStaticText' AND label == '" + title + "' AND visible == 1"), DEFAULT_TIMEOUT);
    }

    public void scrollToTop() {
        WaitUtils.waitForVisibility(driver, HOME_TAB, DEFAULT_TIMEOUT).click();
    }

    /** Scrolls Home until the element's top is in the upper part of the screen, clear of the tab bar. */
    private WebElement bringIntoView(By locator) {
        waitUntil(() -> !driver.findElements(locator).isEmpty());
        int height = driver.manage().window().getSize().getHeight();
        int x = driver.manage().window().getSize().getWidth() / 2;
        WebElement element = driver.findElement(locator);
        for (int i = 0; i < 8; i++) {
            int off = element.getLocation().getY() - height * 15 / 100;
            if (off >= -20 && off <= height * 25 / 100) {
                break;
            }
            int step = Math.max(-height / 2, Math.min(height / 2, off));
            int from = step > 0 ? height * 78 / 100 : height * 25 / 100;
            drag(x, from, x, from - step);
            element = driver.findElement(locator);
        }
        return element;
    }

    private void drag(int fromX, int fromY, int toX, int toY) {
        driver.executeScript("mobile: dragFromToForDuration",
                Map.of("fromX", fromX, "fromY", fromY, "toX", toX, "toY", toY, "duration", 0.1));
        // The preview waits half a second of stillness before it plays.
        try {
            Thread.sleep(1200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
