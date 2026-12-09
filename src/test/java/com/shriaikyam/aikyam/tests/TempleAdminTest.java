package com.shriaikyam.aikyam.tests;

import com.shriaikyam.aikyam.base.BaseTest;
import com.shriaikyam.aikyam.categories.P0;
import com.shriaikyam.aikyam.pages.PriestPage;
import com.shriaikyam.aikyam.pages.ProfilePage;
import com.shriaikyam.aikyam.pages.TempleAccountsPage;
import com.shriaikyam.aikyam.pages.TempleAdminPage;
import com.shriaikyam.aikyam.utils.DeviceControl;
import com.shriaikyam.aikyam.utils.TestData;
import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.experimental.categories.Category;

/**
 * Temple account editing (app PR #711), ported from the Android suite's TempleAdminTest and
 * TempleAccountGapTest: the edit controls, the Temple History editor, and one real history
 * edit that is restored exactly afterwards. Every test switches to the temple account first
 * and back to the personal account at the end.
 *
 * Photo and banner uploads are not changed here: they need an image in the photo picker and
 * would leave the shared test temple with different pictures. Simulator only: the physical
 * test phone's account has no temple.
 */
public class TempleAdminTest extends BaseTest {

    // Long and odd enough not to occur in a real history.
    private static final String MARKER = " QA-TC803-EDIT";
    private static final String DISCARD_MARKER = "QA-TC1804-DISCARD";

    private TempleAccountsPage accounts;
    private TempleAdminPage admin;

    @Before
    public void switchToTempleAccount() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_SEEDED_ACCOUNT, DeviceControl.isSimulator());
        accounts = new TempleAccountsPage(driver);
        admin = new TempleAdminPage(driver);
        Assert.assertTrue("Settings should open from the avatar", new ProfilePage(driver).openSettingsHub());
        Assert.assertTrue("The temple account should be selectable",
                accounts.switchToTemple(TestData.templeAccountName()));
        Assert.assertTrue("The temple navigation should show", accounts.isTempleHomeShown());
        accounts.openTempleTab();
        Assert.assertTrue("The temple profile should show", new PriestPage(driver).isTempleProfileVisible());
    }

    @After
    public void switchBackToPersonalAccount() {
        if (accounts == null) {
            return;
        }
        admin.closeEditorIfOpen();
        // Judged by the devotee home, not the temple tabs: a test can end on a screen with
        // no tab bar at all, which would read as "not on the temple account".
        if (accounts.isDevoteeHomeShown()) {
            return;
        }
        if (new ProfilePage(driver).openSettingsHub()) {
            accounts.switchToPersonal();
        }
        // Fails this test, not a later class: a session left on the temple account strands
        // every later run (see BaseTest.restorePersonalAccountIfOnTemple).
        Assert.assertTrue("Could not get back to the personal account's home after the test",
                accounts.isDevoteeHomeShown());
    }

    @Category(P0.class)
    @Test
    public void TC801_Verify_The_Temple_Profile_Shows_Its_Edit_Controls() {
        Assert.assertTrue("Change banner should be offered", admin.hasChangeBanner());
        Assert.assertTrue("Edit avatar should be offered", admin.hasEditAvatar());
        Assert.assertTrue("Edit Temple History should be offered", admin.hasEditHistory());
    }

    @Category(P0.class)
    @Test
    public void TC802_Verify_The_Temple_History_Editor_Opens_Prefilled_And_Back_Leaves_It_Unchanged() {
        Assert.assertTrue("Edit Temple History should open", admin.openEditHistory());
        Assert.assertTrue("The editor should show with Save", admin.isEditHistoryScreenOpen());
        String shown = admin.historyText();
        Assert.assertNotNull("The history field should be readable", shown);
        Assert.assertFalse("The editor should be prefilled with the current history", shown.isBlank());
        Assert.assertTrue("The character counter should show", admin.isCounterShowing());
        Assert.assertTrue("Back should leave the editor", admin.leaveEditorWithoutSaving());
        Assert.assertTrue("Back should return to the temple profile", admin.isBackOnProfileWithHistory());
    }

    /** Changes the shared test temple's history and restores it exactly in finally. */
    @Test
    public void TC803_Verify_An_Edited_Temple_History_Is_Saved_And_Shown() {
        Assert.assertTrue("Edit Temple History should open", admin.openEditHistory());
        Assert.assertTrue("The editor should show", admin.isEditHistoryScreenOpen());
        String original = admin.historyText();
        Assert.assertNotNull("The current history should be readable", original);
        // Near the limit, the marker replaces the tail so Save is not disabled by the length.
        String edited = original.length() + MARKER.length() <= TempleAdminPage.HISTORY_MAX_LENGTH
                ? original + MARKER
                : original.substring(0, TempleAdminPage.HISTORY_MAX_LENGTH - MARKER.length()) + MARKER;
        boolean changed = false;
        try {
            Assert.assertTrue("The history should accept the edited text", admin.replaceHistory(edited));
            // Set before the save: if tapSave throws after the server saved, it is still restored.
            changed = true;
            Assert.assertTrue("Save should be tappable (edited length " + edited.length() + " of "
                    + TempleAdminPage.HISTORY_MAX_LENGTH + ")", admin.tapSave());
            Assert.assertTrue("The profile should be showing again", admin.waitUntil(admin::isBackOnProfileWithHistory));
            Assert.assertTrue("The edit should show on the profile",
                    admin.waitUntil(() -> admin.profileHistoryContains(MARKER.trim())));
        } catch (AssertionError | RuntimeException failure) {
            // Restore, but report the test's own failure; a failed restore rides along with it.
            if (changed) {
                try {
                    restoreHistory(original);
                } catch (AssertionError | RuntimeException restoreFailure) {
                    failure.addSuppressed(restoreFailure);
                }
            }
            throw failure;
        }
        restoreHistory(original);
    }

    /**
     * Ported from Android TC1803, stricter on iOS: Save also stays disabled while the history
     * is unchanged (re-saving it sent the same text again and toasted "updated").
     */
    @Category(P0.class)
    @Test
    public void TC1803_Verify_Temple_History_Save_Is_Disabled_Until_The_History_Really_Changes() {
        Assert.assertTrue("Edit Temple History should open", admin.openEditHistory());
        Assert.assertTrue("The editor should show", admin.isEditHistoryScreenOpen());
        try {
            Assert.assertTrue("The Save button should be on the editor", admin.isSavePresent());
            Assert.assertTrue("Save must be disabled while the history is unchanged", admin.saveStaysDisabled());

            Assert.assertTrue("The history should clear", admin.replaceHistory(""));
            Assert.assertTrue("The editor should still be open", admin.isSavePresent());
            Assert.assertTrue("Save must be disabled when the history is empty", admin.saveStaysDisabled());

            Assert.assertTrue("Spaces should be typed", admin.replaceHistory("   "));
            Assert.assertTrue("The editor should still be open", admin.isSavePresent());
            Assert.assertTrue("Save must be disabled for whitespace only", admin.saveStaysDisabled());

            Assert.assertTrue("A real edit should be typed", admin.replaceHistory(DISCARD_MARKER));
            Assert.assertTrue("Save should be enabled once the history really changed",
                    admin.waitUntil(admin::isSaveEnabled));
        } finally {
            admin.leaveEditorWithoutSaving();
        }
    }

    @Category(P0.class)
    @Test
    public void TC1804_Verify_An_Unsaved_History_Edit_Is_Discarded_When_Leaving_With_Back() {
        Assert.assertTrue("Edit Temple History should open", admin.openEditHistory());
        try {
            Assert.assertTrue("The editor should show", admin.isEditHistoryScreenOpen());
            String original = admin.historyText();
            Assert.assertNotNull("The current history should be readable", original);
            Assert.assertFalse("The history should not be empty to begin with", original.isBlank());

            Assert.assertTrue("The edit should be typed", admin.appendToHistory(DISCARD_MARKER));
            Assert.assertTrue("Back should leave the editor", admin.leaveEditorWithoutSaving());

            Assert.assertTrue("The profile should be showing again", admin.isBackOnProfileWithHistory());
            Assert.assertFalse("The unsaved edit must not appear on the profile", admin.profileHistoryContains(DISCARD_MARKER));
            Assert.assertTrue("The editor should reopen", admin.openEditHistory());
            Assert.assertEquals("The editor must show the original history", original, admin.historyText());
        } finally {
            admin.closeEditorIfOpen();
        }
    }

    /**
     * Puts the history back by replacing it whole, and judges the result by what the profile
     * shows. The field's read-back is not asserted before Save: if XCUITest trims the value,
     * that check would fail first and leave the marker saved on the shared temple.
     */
    private void restoreHistory(String original) {
        Assert.assertTrue("Edit Temple History should reopen to restore it", admin.openEditHistory());
        Assert.assertTrue("The editor should show", admin.isEditHistoryScreenOpen());
        admin.replaceHistory(original);
        Assert.assertTrue("Save should be tappable to restore the history", admin.tapSave());
        Assert.assertTrue("The profile should be showing again", admin.waitUntil(admin::isBackOnProfileWithHistory));
        Assert.assertTrue("The marker should be gone from the profile",
                admin.waitUntil(() -> !admin.profileHistoryContains(MARKER.trim())));
        // The whole text, not just its opening: reopen the editor and compare what was saved.
        Assert.assertTrue("Edit Temple History should reopen to check the restore", admin.openEditHistory());
        Assert.assertTrue("The editor should show", admin.isEditHistoryScreenOpen());
        String restored = admin.historyText();
        admin.leaveEditorWithoutSaving();
        Assert.assertEquals("The temple's history should be restored exactly",
                original.strip(), restored == null ? null : restored.strip());
    }
}
