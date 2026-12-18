package com.shriaikyam.aikyam.tests;

import com.shriaikyam.aikyam.base.BaseTest;
import com.shriaikyam.aikyam.data.TestData;
import com.shriaikyam.aikyam.pages.DeepLinkPage;
import com.shriaikyam.aikyam.pages.ProfilePage;
import com.shriaikyam.aikyam.pages.SettingsPage;
import com.shriaikyam.aikyam.utils.DeviceControl;
import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

import java.time.Duration;

import static com.shriaikyam.aikyam.pages.DeepLinkPage.payload;

/**
 * Deep links in a priest's temple context. Temple accounts reuse the devotee tab ids for
 * different content (id 1 = Schedules, id 3 = Orders), so RootView makes tab-switch links
 * not routable there (iOS PR #698) - while stream links, which push a route, still work.
 *
 * Each case switches the session to the seeded temple account and back on its own, so it
 * does not depend on PriestTest or on run order.
 *
 * TC314 and the positive control in TC258/TC315 use the ISKCON fallback stream and need it to
 * be LIVE at run time.
 */
public class PriestDeepLinkJourneyTest extends BaseTest {

    private static final Duration LAND = Duration.ofSeconds(30);
    private static final Duration SETTLE = Duration.ofSeconds(5);

    private DeepLinkPage links;

    // Set true whenever @After can't restore the personal account: the session is then stranded on
    // the temple context, so the next @Before fails loudly instead of letting every later case fail
    // for the wrong reason. Cleared on a confirmed switch back.
    private static boolean personalAccountResetFailed = false;

    @Before
    public void switchToTempleAccount() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_SEEDED_ACCOUNT, DeviceControl.isSimulator());
        Assert.assertFalse("A previous test could not switch back to the personal account; the session is "
                + "stranded on the temple context. Reset the simulator/account before re-running.",
                personalAccountResetFailed);
        links = new DeepLinkPage(driver);
        Assert.assertTrue("Precondition: Settings hub opens", new ProfilePage(driver).openSettingsHub());
        Assert.assertTrue("Precondition: temple account selectable", new SettingsPage(driver).switchToTempleAccount());
        Assert.assertTrue("Precondition: Temple tab selected", links.waitForTabSelected("tab.temple", LAND));
    }

    @After
    public void switchBackToPersonalAccount() {
        try {
            driver.activateApp(DeepLinkPage.DEV_BUNDLE_ID);
            ProfilePage profile = new ProfilePage(driver);
            boolean hubOpen = profile.openSettingsHub();
            if (!hubOpen) {
                personalAccountResetFailed = true;
                System.err.println("[PriestDeepLinkJourneyTest] WARNING: Settings hub did not open — "
                        + "account still on the temple context. Next @Before will fail loudly.");
                return;
            }
            boolean switched = new SettingsPage(driver).switchToPersonalAccount();
            personalAccountResetFailed = !switched;
            if (!switched) {
                System.err.println("[PriestDeepLinkJourneyTest] WARNING: switchToPersonalAccount returned "
                        + "false — account still on the temple context. Next @Before will fail loudly.");
            }
        } catch (RuntimeException e) {
            personalAccountResetFailed = true;
            // cleanup must not mask the test verdict, but log so the failure is diagnosable
            System.err.println("[PriestDeepLinkJourneyTest] WARNING: @After cleanup threw: " + e.getMessage());
        }
    }

    /** Tab id 3 is Orders for a temple account: aikyam://explore must not open it. */
    @Test
    public void TC258_Verify_Explore_Deep_Link_Not_Routable_For_Priest_Temple_Account() {
        links.fire("aikyam://explore");
        Assert.assertTrue("Not routable for a temple account - Temple tab must stay, nothing pushed",
                links.staysOnTab("tab.temple", SETTLE));
        Assert.assertFalse("Orders (tab id 3) must not open", links.isTabSelected("tab.orders"));
        assertLinksStillRoute();
    }

    @Test
    public void TC315_Verify_All_Tab_Switch_Deeplinks_Blocked_For_Priest_Temple_Account() {
        for (String link : new String[] {"aikyam://music", "aikyam://events", "aikyam://apps"}) {
            links.fire(link);
            Assert.assertTrue(link + " is not routable for a temple account - Temple tab must stay",
                    links.staysOnTab("tab.temple", SETTLE));
        }
        assertLinksStillRoute();
    }

    /** Positive control: a stream link still routes for a temple account, so a link that never
     * reached the app can't pass the "Temple tab must stay" cases. Only delivery matters here,
     * so the player or the Live feed both count. */
    private void assertLinksStillRoute() {
        links.fire("aikyam://streams/" + TestData.STREAM_VIDEO_ID_ISKCON);
        Assert.assertTrue("Control: a stream link must still route (was the blocked link even delivered?)",
                links.isLivePlayerShown(LAND) || links.isLiveFeedShown(Duration.ofSeconds(5)));
    }

    /** liveId resolves through routeDeepLink to a pushed route, not a tab switch, so the
     * temple-account guard does not apply and the player opens. */
    @Test
    public void TC314_Notify_LiveId_Opens_Stream_Player_For_Priest_Temple_Account() {
        Assume.assumeTrue(DeviceControl.SIMULATOR_ONLY_PUSH, DeviceControl.isSimulator());
        links.allowNotifications();
        restartDriver();
        links = new DeepLinkPage(driver);
        Assert.assertTrue("The banner never appeared - is notification permission granted?",
                links.notifyAndTap("ISKCON live", payload("liveId", TestData.STREAM_VIDEO_ID_ISKCON)));
        Assert.assertTrue("The player for that stream must open",
                links.isLivePlayerShown(LAND));
    }
}
