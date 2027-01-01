package com.shriaikyam.aikyam.tests;

import com.shriaikyam.aikyam.base.BaseTest;
import com.shriaikyam.aikyam.pages.PriestPage;
import com.shriaikyam.aikyam.pages.PriestSettingsPage;
import com.shriaikyam.aikyam.pages.ProfilePage;
import com.shriaikyam.aikyam.pages.SettingsPage;
import org.junit.Assert;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runners.MethodSorters;
import org.junit.Assume;
import com.shriaikyam.aikyam.utils.DeviceControl;
import com.shriaikyam.aikyam.utils.TestData;

/**
 * The priest/temple role, reached from this same devotee login via account-switching
 * (Settings -> Switch account) - discovered during exploratory QA. None of this module
 * had any automation before this pass; it had been assumed to need separate credentials.
 *
 * Pinned to TC-number order for the same reason as AuthenticationTest: TC161 switches
 * the shared session onto the temple account and TC270 switches it back, so every test
 * in between - and every other class that runs after this one - finds the session in
 * the state it expects.
 *
 * TC163 (Orders tab) and TC168 (Order History) assert they do not render the raw "No active
 * temple context" error instead of order data or a designed empty state.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class PriestTest extends BaseTest {

    private static final String TEMPLE_ACCOUNT_NAME = TestData.templeAccountName();

    /** Puts the shared session on the temple account.
     *
     * This and TC270 were missing from the iOS port, while the three tests that DEPEND on
     * them (TC164/166/168) were ported - so the priest tests ran against the devotee
     * account and asserted priest-only UI, and nothing restored the devotee context
     * afterwards. In the 14 Oct p1Rest run that cost 22 of 37 failures: PriestTest's own 2,
     * plus every class sorting after it (ProfileTest 4, SearchJourneyTest 5, SettingsTest 6,
     * StoriesJourneyTest 5) failing wholesale on timeouts. The class doc above already
     * described this contract; only the tests enforcing it were absent. */
    @Test
    public void TC161_Verify_Switch_To_Temple_Account() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_SEEDED_ACCOUNT, DeviceControl.isSimulator());
        ProfilePage profilePage = new ProfilePage(driver);
        SettingsPage settingsPage = new SettingsPage(driver);
        PriestPage priestPage = new PriestPage(driver);

        Assert.assertTrue("Settings hub should open", profilePage.openSettingsHub());
        Assert.assertTrue("Switch account section should be visible",
                settingsPage.isSwitchAccountSectionVisible());
        Assert.assertTrue("Temple account should be selectable",
                settingsPage.switchToTempleAccount());
        Assert.assertTrue("Priest bottom navigation should appear",
                priestPage.isPriestBottomNavVisible());
    }

    /** Regression test for parity audit T4, ported from Android TC163. Temple ids on this
     * backend carry no "temple_" prefix (e.g. T060747), which the Orders tab used to reject
     * and show the raw "No active temple context" error instead of orders or an empty state.
     *
     * Needs an app build from iOS main with #947, whose settings.accountSwitcher and
     * accountSwitcher.* identifiers the switch below uses; older builds lack them. The error
     * check polls (isAnyVisible, up to 8 s), so an error that renders after the segment
     * labels is still caught. */
    @Test
    public void TC163_Verify_Orders_Screen_Does_Not_Show_Session_Error() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_SEEDED_ACCOUNT, DeviceControl.isSimulator());
        // Each test opens a fresh session and the app can reopen on the personal account,
        // so switch here instead of relying on TC161's switch surviving the relaunch.
        Assert.assertTrue("Settings hub should open", new ProfilePage(driver).openSettingsHub());
        Assert.assertTrue("Temple account should be selectable",
                new SettingsPage(driver).switchToTempleAccount());
        PriestPage priestPage = new PriestPage(driver);
        priestPage.tapOrdersTab();

        Assert.assertTrue("Orders screen should be reachable", priestPage.isOrdersScreenVisible());
        Assert.assertFalse(
                "Orders should show order data or a designed empty state, not a raw session error",
                priestPage.isTempleContextErrorVisible()
        );
    }

    @Test
    public void TC164_Verify_Priest_Events_Tab_Opens() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_SEEDED_ACCOUNT, DeviceControl.isSimulator());
        switchToTempleAccount();
        PriestPage priestPage = new PriestPage(driver);
        priestPage.tapEventsTab();

        Assert.assertFalse(
                "Priest Events tab should not show the session error either",
                priestPage.isTempleContextErrorVisible()
        );
    }

    /** The Apps and Services placeholder tabs ("Coming Soon") are hidden from the priest bar on iOS
     * (MainTabView.showsPriestPlaceholderTabs = false): the bar is Temple, Orders, Events. */
    @Test
    public void TC166_Verify_Priest_Bar_Hides_The_Apps_And_Services_Placeholders() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_SEEDED_ACCOUNT, DeviceControl.isSimulator());
        switchToTempleAccount();
        PriestPage priestPage = new PriestPage(driver);

        Assert.assertTrue("The priest bar should show Temple, Orders and Events", priestPage.isPriestBottomNavVisible());
        Assert.assertTrue("Apps and Services must not be in the priest bar", priestPage.arePlaceholderTabsHidden());
    }

    /** Regression test - see class doc. Reached via the priest Settings screen (not the
     * Orders tab). */
    @Test
    public void TC168_Verify_Priest_Settings_Order_History_Does_Not_Show_Session_Error() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_SEEDED_ACCOUNT, DeviceControl.isSimulator());
        switchToTempleAccount();
        ProfilePage profilePage = new ProfilePage(driver);
        PriestSettingsPage priestSettingsPage = new PriestSettingsPage(driver);

        // The temple context no longer lists Order History (it moved to the Orders tab, TC163), so what
        // is left to guard here is that the temple Settings opens without the raw session error.
        Assert.assertTrue("Priest Settings should open", profilePage.openSettingsHub());
        Assert.assertFalse(
                "Priest Settings should show its sections, not a raw session error",
                priestSettingsPage.isTempleContextErrorVisible()
        );
    }


    /** Restores the shared session to the personal/devotee account. Every other class in
     * the suite assumes that starting state - without this, PriestTest leaves the session
     * on the temple account and poisons everything that follows it. */
    @Test
    public void TC270_Verify_Switch_Back_To_Personal_Account() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_SEEDED_ACCOUNT, DeviceControl.isSimulator());
        ProfilePage profilePage = new ProfilePage(driver);
        SettingsPage settingsPage = new SettingsPage(driver);

        Assert.assertTrue("Settings hub should open", profilePage.openSettingsHub());
        Assert.assertTrue("Personal account should be selectable",
                settingsPage.switchToPersonalAccount());
    }

    /** Each test opens a fresh session and the app reopens on the personal account. */
    private void switchToTempleAccount() {
        Assert.assertTrue("Settings hub should open", new ProfilePage(driver).openSettingsHub());
        Assert.assertTrue("Temple account should be selectable", new SettingsPage(driver).switchToTempleAccount());
    }
}
