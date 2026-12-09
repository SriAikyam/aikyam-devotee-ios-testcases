package com.shriaikyam.aikyam.tests;

import com.shriaikyam.aikyam.base.BaseTest;
import com.shriaikyam.aikyam.pages.ExplorePage;
import com.shriaikyam.aikyam.pages.HomePage;
import org.junit.After;
import org.junit.Assert;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;

/**
 * iOS PR #705 (#669): on Explore's Temples tab, pressing Search on a temple's exact name opens
 * that temple (temples/suggest exact match, ignoring case and leading/trailing spaces; spaces
 * inside the name are not collapsed). A partial name keeps the normal search.
 *
 * Needs an app build from iOS main with #705 and #947 (the explore.* and temple.follow
 * identifiers). TC366 uses {@link #DEV_TEMPLE}, a temple on the dev backend; on a backend
 * without it the test skips rather than fails.
 */
public class TempleSuggestSearchTest extends BaseTest {

    /** A dev temple, typed with the outer spaces and mixed case the exact match ignores. */
    static final String DEV_TEMPLE = "  veerananjanaswamy TEMPLE mulbagal  ";
    private static final String DEV_TEMPLE_FRAGMENT = "veerananjanaswamy";
    private static final String PARTIAL_QUERY = "Veera";
    /** The suggest call fires 150 ms after typing stops and nothing on screen shows its
     * result (there is no dropdown), so this is a fixed wait: debounce plus a dev response. */
    private static final long SUGGEST_DEBOUNCE_AND_RESPONSE_MS = 3000;

    private ExplorePage explore;

    @Before
    public void openExploreTemples() {
        explore = new ExplorePage(driver);
        new HomePage(driver).tapExploreTab();
        // Temples is Explore's first and default tab; its placeholder proves it is selected.
        Assert.assertTrue("Explore should open on the Temples tab", explore.isTempleSearchVisible());
        // Same path the PR was verified on: Temples -> List, then search.
        explore.switchToListView();
    }

    @After
    public void leaveExplore() {
        if (!explore.isTempleSearchVisible()) {
            explore.navigateBack();
        }
        explore.clearTempleSearch();
    }

    @Test
    public void TC366_Exact_Temple_Name_Submit_Opens_Temple_Profile() {
        Assert.assertTrue("Query should land in the field", explore.typeQuery(DEV_TEMPLE));
        waitForSuggestResponse();
        explore.submitQuery();

        // temple.follow is there whatever it reads (Follow / Following / an owner's account).
        if (!explore.waitForTempleProfile()) {
            Assume.assumeFalse("Dev temple '" + DEV_TEMPLE.trim() + "' is not on this backend",
                    explore.waitForResultsContaining(DEV_TEMPLE_FRAGMENT, 5).isEmpty());
            Assert.fail("Search on an exact temple name should open that temple's profile,"
                    + " but the normal search results showed instead");
        }
        Assert.assertFalse("The search capsule should be gone on the temple profile",
                explore.isTempleSearchVisible());
    }

    @Test
    public void TC367_Partial_Temple_Name_Submit_Stays_On_Explore() {
        Assert.assertTrue("Query should land in the field", explore.typeQuery(PARTIAL_QUERY));
        waitForSuggestResponse();
        explore.submitQuery();

        Assert.assertTrue("Search on a partial name should show the search results or the empty state",
                explore.waitForListContent());
        Assert.assertFalse("A partial name must not open a temple profile",
                explore.isTempleProfileVisible());
        Assert.assertTrue("The search capsule should still be on screen", explore.isTempleSearchVisible());
        Assert.assertEquals("Search on a partial name should keep the query on Explore",
                PARTIAL_QUERY, explore.searchFieldText());
    }

    private static void waitForSuggestResponse() {
        try {
            Thread.sleep(SUGGEST_DEBOUNCE_AND_RESPONSE_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
