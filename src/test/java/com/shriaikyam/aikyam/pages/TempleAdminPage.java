package com.shriaikyam.aikyam.pages;

import io.appium.java_client.ios.IOSDriver;
import io.appium.java_client.AppiumBy;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import java.util.List;

/**
 * Temple account editing on TempleAccountHomeView (app PR #711), ported from the Android
 * suite's TempleAdminPage. The banner and avatar controls fall back to their English
 * labels; the history editor is identifier-only (all on app main since iOS #947).
 */
public class TempleAdminPage extends BasePage {

    /** TempleHistoryEditSheet.maxLength in the app. */
    public static final int HISTORY_MAX_LENGTH = 5000;

    private final By changeBanner = id("templeHome.banner.edit");
    private final By editAvatar = id("templeHome.avatar.edit");
    private final By editHistory = id("temple.history.edit");
    private final By historyField = id("temple.history.field");
    private final By historyCounter = id("temple.history.counter");
    private final By saveAction = id("temple.history.save");
    private final By historyTitle = text("Temple History");

    public TempleAdminPage(IOSDriver driver) {
        super(driver);
    }

    public boolean hasChangeBanner() {
        return isAnyVisible(changeBanner, accessibilityId("Change banner"));
    }

    public boolean hasEditAvatar() {
        return isAnyVisible(editAvatar, accessibilityId("Change profile photo"));
    }

    public boolean hasEditHistory() {
        return scrollUntilVisible(4, editHistory, accessibilityId("Edit Temple History"));
    }

    public boolean openEditHistory() {
        return hasEditHistory() && tapFirstVisible(editHistory, accessibilityId("Edit Temple History"));
    }

    public boolean isEditHistoryScreenOpen() {
        return isAnyVisible(historyField) && isAnyVisible(saveAction);
    }

    private WebElement field() {
        List<WebElement> fields = driver.findElements(historyField);
        return fields.isEmpty() ? null : fields.get(0);
    }

    public String historyText() {
        WebElement field = field();
        if (field == null) {
            return null;
        }
        String value = field.getAttribute("value");
        return value == null ? "" : value;
    }

    /** "<length> / <limit>", the limit formatted for the locale (e.g. "18 / 5,000"): true
     * when the count is the field's real length and the limit is HISTORY_MAX_LENGTH. */
    public boolean isCounterShowing() {
        if (!isAnyVisible(historyCounter)) {
            return false;
        }
        String label = driver.findElement(historyCounter).getAttribute("label");
        String text = historyText();
        if (label == null || text == null) {
            return false;
        }
        String[] parts = label.replaceAll("[^0-9/]", "").split("/");
        return parts.length == 2
                && parts[0].equals(String.valueOf(text.length()))
                && parts[1].equals(String.valueOf(HISTORY_MAX_LENGTH));
    }

    /** Replaces the whole history with {@code text}. */
    public boolean replaceHistory(String text) {
        WebElement field = field();
        if (field == null) {
            return false;
        }
        field.click();
        waitUntilFocused(field);
        field.clear();
        // clear() selects all and deletes; whitespace-only text offers nothing to select,
        // so delete whatever is left key by key.
        String left = historyText();
        if (left != null && !left.isEmpty()) {
            field.sendKeys("\b".repeat(left.length()));
        }
        if (!text.isEmpty()) {
            field.sendKeys(text);
        }
        // No hideKeyboardIfShown() in this editor: WDA cannot dismiss the keyboard here, and the
        // fallback taps the keyboard's return key, which types "\n" into this multi-line field
        // (an emptied history then read back as "\n"). Save stays above the keyboard.
        return text.equals(historyText());
    }

    public boolean appendToHistory(String text) {
        WebElement field = field();
        if (field == null) {
            return false;
        }
        String before = historyText();
        field.click();
        waitUntilFocused(field);
        field.sendKeys(text);
        // Keyboard left up on purpose; see replaceHistory.
        String after = historyText();
        return after != null && after.length() > (before == null ? 0 : before.length()) && after.contains(text);
    }

    public boolean isSavePresent() {
        return isAnyVisible(saveAction);
    }

    /** Save stays disabled for the whole settle window, so a button that enables a moment
     * after typing is caught. Callers assert isSavePresent() first: a missing button is
     * not "disabled". */
    public boolean saveStaysDisabled() {
        long end = System.currentTimeMillis() + SAVE_SETTLE_MS;
        do {
            if (isSaveEnabled()) {
                return false;
            }
            pause(250);
        } while (System.currentTimeMillis() < end);
        return true;
    }

    private static final long SAVE_SETTLE_MS = 2000;

    private static void pause(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public boolean isSaveEnabled() {
        List<WebElement> save = driver.findElements(saveAction);
        return !save.isEmpty() && save.get(0).isEnabled();
    }

    public boolean tapSave() {
        // On a small screen the keyboard sits over Save Changes (enabled, but not displayed).
        hideKeyboardIfShown();
        return isSaveEnabled() && tapFirstVisible(saveAction);
    }

    /** Leaves the editor without saving; true once the temple profile shows again. */
    public boolean leaveEditorWithoutSaving() {
        if (!isVisibleNow(historyField)) {
            return true;
        }
        navigateBack();
        return waitUntilGone(historyField);
    }

    public void closeEditorIfOpen() {
        if (isVisibleNow(historyField)) {
            leaveEditorWithoutSaving();
        }
    }

    public boolean isBackOnProfileWithHistory() {
        return isAnyVisible(historyTitle) && isAnyVisible(editHistory, accessibilityId("Edit Temple History"));
    }

    /** A visible text on the profile containing the fragment: the history text has no
     * identifier, so this looks only at displayed static texts, not the whole page source
     * (which also holds hidden tabs and an unmounted editor). */
    public boolean profileHistoryContains(String fragment) {
        return !visibleElements(AppiumBy.iOSNsPredicateString(
                "type == 'XCUIElementTypeStaticText' AND label CONTAINS " + predicateLiteral(fragment))).isEmpty();
    }
}
