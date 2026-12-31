package com.shriaikyam.aikyam.tests;

import com.shriaikyam.aikyam.base.BaseTest;
import com.shriaikyam.aikyam.pages.BasePage;
import com.shriaikyam.aikyam.pages.ExplorePage;
import com.shriaikyam.aikyam.pages.HomeCardsPage;
import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.Test;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Home in line with Android (aikyam-devotee-ios #1054 to #1059). Read-only: nothing here
 * changes the account. Offline (#1054's main case) stays a hand check: XCUITest can't switch the network off.
 */
public class HomeParityJourneyTest extends BaseTest {

    private static final List<String> CARDS = List.of("Mantras", "Sankalpa", "Popular videos", "Temples near you",
            "Temple Posts", "Devotional Songs", "Request a feature");

    @Override
    protected boolean reuseDriverAcrossTests() {
        return true;
    }

    @AfterClass
    public static void quitSharedDriver() {
        releaseSharedDriver();
    }

    private HomeCardsPage home() {
        HomeCardsPage home = new HomeCardsPage(driver);
        home.scrollToTop();
        return home;
    }

    /** #1054: online, every card loads and none is left on its error. #1058: the new titles. */
    @Test
    public void TC1901_Verify_Home_Cards_Load_With_No_Retry() {
        HomeCardsPage home = home();
        for (String card : CARDS) {
            Assert.assertTrue(card + " should be on Home", home.hasCard(card));
        }
        Assert.assertEquals("No card should be asking to retry while online", 0, home.retryButtons());
    }

    /** #1055. */
    @Test
    public void TC1902_Verify_Temples_Near_You_Shows_At_Most_Three() {
        int temples = home().temples();
        Assert.assertTrue("Temples near you should show 1 to 3 temples, was " + temples, temples >= 1 && temples <= 3);
    }

    /** #1055: Explore opens over Home, so Back returns to Home. */
    @Test
    public void TC1903_Verify_Temples_See_All_Opens_Explore_And_Back_Returns_Home() {
        HomeCardsPage home = home();
        home.openTemplesSeeAll();
        Assert.assertTrue("See all should open Explore", new ExplorePage(driver).isExploreVisible());
        BasePage.navigateBack(driver);
        Assert.assertTrue("Back should return to Home", home.isShowingCard("Temples near you"));
    }

    /** #1056. */
    @Test
    public void TC1904_Verify_Heading_Date_Follows_Tomorrow() {
        HomeCardsPage home = home();
        DateTimeFormatter format = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH);
        String today = home.headingDate();
        String tomorrow = LocalDate.now().plusDays(1).format(format).toUpperCase(Locale.ENGLISH);
        home.tapPanchangDay("Tomorrow");
        try {
            Assert.assertTrue("The heading should show " + tomorrow, home.headingDateIs(tomorrow));
        } finally {
            home.tapPanchangDay("Today");
        }
        Assert.assertTrue("Today should bring " + today + " back", home.headingDateIs(today));
    }

    /** #1057. */
    @Test
    public void TC1905_Verify_Video_Sound_Stays_On_For_The_Next_Video() {
        HomeCardsPage home = home();
        home.unmutePopularVideo();
        try {
            Assert.assertTrue("The tapped video should have its sound on", home.soundIsOn());
            home.swipeToNextVideo();
            Assert.assertTrue("The next video should keep the sound on", home.soundIsOn());
        } finally {
            home.mute();
        }
    }

    /** #1059: today's sankalpa, or the intro on an account with none. The streak opens the Tracker. */
    @Test
    public void TC1906_Verify_Sankalpa_Card_And_Its_Streak_Opens_The_Tracker() {
        HomeCardsPage home = home();
        Assert.assertTrue("Sankalpa should show Recite, Offered today or Start", home.showsTodaysSankalpaOrIntro());
        if (home.hasStreak()) {
            home.openStreak();
            Assert.assertTrue("The streak should open the Tracker", home.isTrackerOpen());
            BasePage.navigateBack(driver);
            Assert.assertTrue("Back should return to Home", home.isShowingCard("Sankalpa"));
        }
    }
}
