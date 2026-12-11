package com.shriaikyam.aikyam.tests;

import com.shriaikyam.aikyam.base.BaseTest;
import com.shriaikyam.aikyam.categories.P0;
import com.shriaikyam.aikyam.pages.ProfilePage;
import com.shriaikyam.aikyam.pages.TempleAccountsPage;
import com.shriaikyam.aikyam.utils.DeviceControl;
import com.shriaikyam.aikyam.utils.TestData;
import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import org.junit.experimental.categories.Category;

import java.util.HashSet;
import java.util.List;

/**
 * The account switcher lists every temple the user can act as (app PR #710, issue #658):
 * temples from priest/me and users/profiles, each once. Every test starts and ends on the
 * personal account, so later classes find the session as they expect.
 *
 * The temple is {@link TestData#templeAccountName()}. Simulator only: the physical test
 * phone's account has no temple.
 */
public class TempleAccountsTest extends BaseTest {

    private static final String TEMPLE = TestData.templeAccountName();

    private TempleAccountsPage accounts;

    @Before
    public void openSwitcher() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_SEEDED_ACCOUNT, DeviceControl.isSimulator());
        accounts = new TempleAccountsPage(driver);
        Assert.assertTrue("Settings should open from the avatar", new ProfilePage(driver).openSettingsHub());
        Assert.assertTrue("The account switcher should show", accounts.isSwitcherVisible());
    }

    @After
    public void backToPersonalAccount() {
        // Judged by the devotee home, not the temple tabs: a test can end on a screen with
        // no tab bar at all, which would read as "not on the temple account".
        if (accounts == null || accounts.isDevoteeHomeShown()) {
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
    public void TC1805_Verify_The_Switcher_Lists_Every_Linked_Temple_Once() {
        List<String> templeIds = accounts.templeRowIds();
        Assert.assertFalse("At least one temple account should be listed", templeIds.isEmpty());
        Assert.assertEquals("Each temple should be listed once: " + templeIds,
                new HashSet<>(templeIds).size(), templeIds.size());
        Assert.assertTrue("The test account's temple '" + TEMPLE + "' should be listed",
                accounts.isTempleListed(TEMPLE));
    }

    @Category(P0.class)
    @Test
    public void TC1806_Verify_Switching_Into_A_Temple_Opens_Its_Temple_Home() {
        Assert.assertTrue("The temple account should be selectable", accounts.switchToTemple(TEMPLE));
        Assert.assertTrue("The temple navigation should show", accounts.isTempleHomeShown());

        Assert.assertTrue("The temple home should show that temple's name", accounts.isTempleNameShown(TEMPLE));
    }

    /** Ported from the Android suite's TempleAccountGapTest. */
    @Category(P0.class)
    @Test
    public void TC1801_Verify_Switching_Back_To_The_Personal_Account_Restores_The_Devotee_Home_And_Tabs() {
        Assert.assertTrue("The temple account should be selectable", accounts.switchToTemple(TEMPLE));
        Assert.assertTrue("The temple navigation should show", accounts.isTempleHomeShown());

        Assert.assertTrue("Settings should open from the temple account", new ProfilePage(driver).openSettingsHub());
        Assert.assertTrue("The personal account should be selectable", accounts.switchToPersonal());

        Assert.assertTrue("The devotee home and its Home/Explore/Music tabs should show", accounts.isDevoteeHomeShown());
        Assert.assertFalse("The temple-only tabs must be gone", accounts.isOnTempleAccount());
    }
}
