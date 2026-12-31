package com.shriaikyam.aikyam.tests;

import com.shriaikyam.aikyam.base.BaseTest;
import com.shriaikyam.aikyam.pages.HomeScreenPage;
import com.shriaikyam.aikyam.pages.HomeScreenPage.Node;
import com.shriaikyam.aikyam.pages.HomeScreenPage.Nodes;
import com.shriaikyam.aikyam.utils.DeviceControl;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runners.MethodSorters;
import org.openqa.selenium.ScreenOrientation;
import org.openqa.selenium.WebDriverException;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Every card on Home, from the header to Coming soon. TC4001 to TC4132 are the cases TC-001 to TC-132 of the
 * iOS Home QA report. Read-only for the account: nothing is sent, liked, followed, subscribed to or signed out,
 * and a location a test picks is put back. English app language.
 */
@FixMethodOrder(MethodSorters.NAME_ASCENDING)    // TC4132 looks for crash reports, so it runs last
public class HomeScreenTest extends BaseTest {

    private static final List<String> DEITIES = List.of("Shiva", "Ganesha", "Vishnu", "Devi");
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
    private static final Pattern TIMING = Pattern.compile(
            "(\\d{1,2}:\\d\\d [AP]M) to (\\d{1,2}:\\d\\d [AP]M), (.+?), (good time|time to avoid)(, now)?");
    private static final Pattern TEMPLE = Pattern.compile("(.+), ([\\d.]+) (k?m)");
    private static final Pattern WATCHING = Pattern.compile("([\\d.]+)([KkMm]?) watching|^([\\d.]+)([KkMm]?), ");
    private static final int MINUTES_OFF = 5;

    private static Set<String> crashesBefore = Set.of();
    private static boolean resetDone;

    private HomeScreenPage home;

    private record Timing(int start, int end, String name, boolean good, boolean now) {
    }

    private record Temple(String name, double metres) {
    }

    @Override
    protected boolean reuseDriverAcrossTests() {
        return true;
    }

    /** Once per class, for its account check. After that HomeScreenPage.top() brings each test back to Home, which
     * saves about 20 s a test: Home's tree is large and the shared reset looks things up in it one by one. */
    @Override
    protected boolean shouldResetToHome() {
        boolean first = !resetDone;
        resetDone = true;
        return first;
    }

    @BeforeClass
    public static void noteCrashReports() {
        resetDone = false;
        crashesBefore = crashReports();
    }

    @AfterClass
    public static void quitSharedDriver() {
        releaseSharedDriver();
    }

    @Before
    public void openHome() {
        home = new HomeScreenPage(driver);
    }

    @After
    public void stopMusic() {
        if (home != null) {
            home.stopMusic();
        }
    }

    // ---- header ----

    @Test
    public void TC4001_Verify_Cold_Launch_Shows_Panchang_Within_Five_Seconds() {
        List<Long> runs = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            driver.terminateApp(home.bundleId());
            home.pause(1000);
            long start = System.currentTimeMillis();
            driver.activateApp(home.bundleId());
            assertTrue("Home should show Panchang timings within 25 s", home.becomesTrue(25, () -> !timings(home.home()).isEmpty()));
            runs.add(System.currentTimeMillis() - start);
        }
        Collections.sort(runs);
        assertTrue("Median launch should be 5 s or less, runs were " + runs + " ms", runs.get(1) <= 5000);
    }

    @Test
    public void TC4002_Verify_Every_Card_Is_On_Home_In_Order() {
        Nodes page = home.top();
        double last = 0;
        for (String title : List.of("Full Panchang ›", "Mantra", "Sankalpa", "Popular videos", "Temples near you", "Temple Posts",
                "Live Darshan", "Songs", "Request a feature", "Coming soon to Aikyam", "You're all caught up for today")) {
            Node card = page.first(n -> n.label().equals(title));
            assertNotNull(title + " should be on Home", card);
            assertTrue(title + " is out of order", card.y() >= last);
            last = card.y();
        }
        List<String> errors = page.labels().stream().filter(l -> l.contains("Couldn't load") || l.contains("aren't available")).toList();
        assertTrue("No card should show an error: " + errors, errors.isEmpty());
    }

    @Test
    public void TC4003_Verify_Header_Date_Is_The_Phones_Date() {
        String expected = today().format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH)).toUpperCase(Locale.ENGLISH);
        assertNotNull("The header should show " + expected, home.top().text(expected));
    }

    @Test
    public void TC4004_Verify_Header_Shows_The_Deity_Of_The_Day() {
        String deity = Map.of(DayOfWeek.MONDAY, "Somavaram · Shiva", DayOfWeek.TUESDAY, "Mangalavaram · Hanuman",
                DayOfWeek.WEDNESDAY, "Budhavaram · Ganesha", DayOfWeek.THURSDAY, "Guruvaram · Raghavendra Swamy",
                DayOfWeek.FRIDAY, "Sukravaram · Lakshmi", DayOfWeek.SATURDAY, "Sanivaram · Srinivasa",
                DayOfWeek.SUNDAY, "Ravivaram · Surya").get(today().getDayOfWeek());
        home.top();
        assertTrue("The header picture should be " + deity, home.screen().labels().contains(deity));
    }

    @Test
    public void TC4005_Verify_Apps_Opens_And_Back_Returns_Home() {
        home.tap(home.top().id("home.apps"));
        assertTrue("Apps should show Panchang and Stotragalu", home.becomesTrue(6, () -> {
            Nodes apps = home.screen();
            return apps.id("apps.card.panchang") != null && apps.id("apps.card.stotragalu") != null;
        }));
        home.tap(home.screen().id("apps.back"));
        assertGone("apps.back", "Back should close Apps");
    }

    @Test
    public void TC4006_Verify_Profile_Opens_Settings_And_Back_Returns_Home() {
        home.tap(home.top().first(n -> n.id().equals("header.account") && n.label().equals("Profile")));
        assertTrue("Settings should show the signed-in account", home.becomesTrue(10, () -> home.screen().id("profile.name") != null));
        home.tap(home.screen().id("BackButton"));
        assertGone("profile.name", "Back should close Settings");
    }

    // ---- Panchang ----

    @Test
    public void TC4010_Verify_Panchang_Card_Shows_Todays_Basics() {
        Nodes page = home.top();
        assertNotNull("Masa, tithi and paksha should show", tithi(page));
        assertTrue("Today should be selected", page.button("Today").isSelected());
        assertEquals("Timings before Show all", 3, timings(page).size());
        assertNotNull("Full Panchang should be on the card", page.button("Full Panchang ›"));
        assertFalse("The city should show", home.city().isBlank());
    }

    @Test
    public void TC4011_Verify_Show_All_And_Show_Fewer_Timings() {
        int promised = Integer.parseInt(home.top().buttonLike("Show all \\d+ timings").label().replaceAll("\\D", ""));
        List<Integer> starts = timings(home.showAllTimings()).stream().map(Timing::start).toList();
        assertEquals("Show all should list as many timings as it says", promised, starts.size());
        assertEquals("Timings should be earliest first", starts.stream().sorted().toList(), starts);
        home.open("Show fewer timings", page -> page.button("Show fewer timings"));
        assertTrue("Show fewer should go back to 3", home.becomesTrue(4, () -> timings(home.home()).size() == 3));
    }

    @Test
    public void TC4012_Verify_Each_Timing_Is_Marked_Good_Or_To_Avoid() {
        home.top();
        List<Timing> all = timings(home.showAllTimings());
        assertFalse("Timings should show", all.isEmpty());
        for (Timing timing : all) {
            boolean good = timing.name().matches("(Abhijit|Amrit|Brahma).*");
            assertEquals(timing.name() + " should be marked " + (good ? "good" : "to avoid"), good, timing.good());
        }
    }

    @Test
    public void TC4013_Verify_Now_Badge_Is_On_The_Running_Timing() {
        home.top();
        List<Timing> all = timings(home.showAllTimings());
        int now = minutes(phoneTime().toLocalTime());
        List<String> expected = all.stream()
                .filter(t -> t.start() <= now && now < t.end() + (t.end() < t.start() ? 1440 : 0))
                .max(Comparator.comparingInt(Timing::start)).map(t -> List.of(t.name())).orElse(List.of());
        assertEquals("NOW belongs on the timing that started last, or on none", expected,
                all.stream().filter(Timing::now).map(Timing::name).toList());
    }

    @Test
    public void TC4014_Verify_Timings_Match_The_Sun_In_Bengaluru() {
        home.top();
        assumeInBengaluru();
        assertTimingsMatchTheSun(timings(home.showAllTimings()), today());
    }

    @Test
    public void TC4015_Verify_Tomorrow_Shows_Its_Own_Timings() {
        Nodes page = home.top();
        assumeInBengaluru();
        String tithiToday = tithi(page).label();
        home.tap(page.button("Tomorrow"));
        try {
            assertTrue("Tomorrow should be selected", home.becomesTrue(5, () -> home.home().button("Tomorrow").isSelected()));
            home.pause(1500);
            List<Timing> tomorrow = timings(home.showAllTimings());
            assertTrue("Tomorrow should have no NOW badge", tomorrow.stream().noneMatch(Timing::now));
            assertTimingsMatchTheSun(tomorrow, today().plusDays(1));
        } finally {
            home.tap(home.top().button("Today"));
        }
        assertTrue("Today should bring " + tithiToday + " back", home.becomesTrue(5, () -> tithi(home.home()).label().equals(tithiToday)));
    }

    @Test
    public void TC4016_Verify_Full_Panchang_Matches_Home() {
        String tithi = tithi(home.top()).label().replaceAll(".*MASA, (.+) · .*", "$1");
        Timing abhijit = timings(home.showAllTimings()).stream().filter(t -> t.name().startsWith("Abhijit")).findFirst().orElseThrow();
        String times = clock(abhijit.start()) + " – " + clock(abhijit.end());
        home.top();
        home.open("Full Panchang", page -> page.button("Full Panchang ›"));
        assertTrue("Full Panchang should load", home.becomesTrue(20, () -> home.screen().first(n -> n.label().contains("CURRENT TITHI")) != null));
        home.pause(1000);
        Nodes full = home.screen();
        String text = String.join(" | ", full.labels());
        home.tap(full.button("Back"));
        assertGone("miniapp.webview", "Back should close Full Panchang");
        String date = today().format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH));
        assertTrue("Full Panchang should be on " + date, text.contains(date));
        assertNotNull("Full Panchang should show the same tithi, " + tithi, full.text(tithi));
        assertTrue("Full Panchang should show the same Abhijit time, " + times, text.contains(times));
    }

    // ---- location ----

    @Test
    public void TC4020_Verify_Picked_Area_Changes_Panchang_And_Temples() {
        home.useCurrentLocation();
        assumeInBengaluru();
        List<Temple> before = temples(home.home());
        try {
            home.pickLocation("Jayanagar");
            assertTrue("Panchang should show Jayanagar, was " + home.city(), home.city().contains("Jayanagar"));
            assertTrue("Temples near you should change to Jayanagar", home.becomesTrue(10, () -> {
                Nodes page = home.home();
                return home.templesCard(page).textLike("Jayanagar.*") != null && !temples(page).isEmpty() && !temples(page).equals(before);
            }));
            assertTimingsMatchTheSun(timings(home.showAllTimings()), today());
        } finally {
            home.useCurrentLocation();
        }
    }

    @Test
    public void TC4021_Verify_Picked_Area_Survives_A_Restart() {
        home.top();
        assumeInBengaluru();
        try {
            home.pickLocation("Jayanagar");
            home.relaunch();
            assertTrue("Home should still show Jayanagar, was " + home.city(), home.city().contains("Jayanagar"));
        } finally {
            home.useCurrentLocation();
        }
    }

    @Test
    public void TC4023_Verify_Get_Current_Location_Goes_Back_To_The_Phones_City() {
        home.useCurrentLocation();
        assumeInBengaluru();
        String own = home.city();
        try {
            home.pickLocation("Jayanagar");
        } finally {
            home.useCurrentLocation();
        }
        assertEquals("Get current location should bring the phone's city back", own, home.city());
    }

    @Test
    public void TC4024_Verify_Unknown_Place_Shows_A_Message_And_Keeps_The_City() {
        home.top();
        String city = home.city();
        home.searchLocation("zzqqxxzz");
        Node message = home.emptySearchMessage();
        home.closeOverlay();
        home.top();
        assertNotNull("A place that does not exist should show a message", message);
        assertEquals("Cancel should keep the city", city, home.city());
    }

    // ---- Mantra ----

    @Test
    public void TC4030_Verify_Mantra_Card_Content() {
        Nodes page = home.top();
        assertEquals("Selected deity", List.of("Popular"), home.selectedChips(home.mantraCard(page)));
        assertEquals("Mantras on the card: " + home.mantras(page), 3, home.mantras(page).size());
    }

    @Test
    public void TC4031_Verify_Mantra_Deity_Filters() {
        home.top();
        home.show(page -> home.mantraCard(page).buttonLike("See more .*mantras ›"));
        List<String> popular = home.mantras(home.home());
        List<String> deities = home.mantraDeities(home.home());
        assertFalse("The card should offer deities", deities.isEmpty());
        Set<List<String>> lists = new HashSet<>();
        for (String deity : deities) {
            tapMantraDeity(deity);
            Nodes page = home.home();
            assertEquals("Selected deity", List.of(deity), home.selectedChips(home.mantraCard(page)));
            assertNotNull("See more should name " + deity, home.mantraCard(page).button("See more " + deity + " mantras ›"));
            assertFalse(deity + " should show mantras", home.mantras(page).isEmpty());
            lists.add(home.mantras(page));
        }
        assertEquals("Each deity should show its own mantras: " + lists, deities.size(), lists.size());
        tapMantraDeity("Popular");
        assertEquals("Popular should bring the first list back", popular, home.mantras(home.home()));
    }

    @Test
    public void TC4032_Verify_More_Deities_Lists_As_Many_As_It_Says_And_Filters() {
        home.top();
        Set<String> onHome = new HashSet<>(home.home().labels());
        int promised = Integer.parseInt(openMoreMantraDeities().value().replace("+", ""));
        Set<String> deities = new TreeSet<>();
        for (int i = 0; i < 5; i++) {
            deities.addAll(sheetRows(onHome));
            home.drag(300, 740, 300, 420, false);
        }
        home.closeOverlay();
        assertEquals("The list should match the chip: " + deities, promised, deities.size());

        home.top();
        openMoreMantraDeities();
        String deity = sheetRows(onHome).get(0);
        home.tap(home.screen().button(deity));
        boolean filtered = home.becomesTrue(6, () -> home.mantraCard(home.home()).button("See more " + deity + " mantras ›") != null);
        home.top();
        tapMantraDeity("Popular");
        assertTrue(deity + " mantras should show", filtered);
    }

    @Test
    public void TC4033_Verify_Mantra_Plays_And_Pauses_On_Home() {
        home.top();
        String mantra = home.open("A mantra", this::firstMantra).label().substring(5);
        assertTrue("The mini player should show " + mantra, home.miniPlayerShows(mantra));
        assertEquals("Playing should stay on Home", "Home", home.currentTab());
        assertTrue("The button should change to Pause", home.becomesTrue(10, () -> home.mantraCard(home.home()).button("Pause " + mantra) != null));
        home.open("Pause", page -> home.mantraCard(page).button("Pause " + mantra));
        assertTrue("Pause should work", home.becomesTrue(6, () -> home.mantraCard(home.home()).button("Play " + mantra) != null));
        home.open("Play", page -> home.mantraCard(page).button("Play " + mantra));
        assertTrue("Play should work again", home.becomesTrue(8, () -> home.mantraCard(home.home()).button("Pause " + mantra) != null));
        home.stopMusic();
        assertGone("miniPlayer.open", "Stop should close the mini player");
    }

    @Test
    public void TC4034_Verify_Only_The_Tapped_Chant_Count_Is_Selected() {
        home.top();
        assertNotNull("A mantra should have count buttons", home.show(page -> page.button("Chant 11 times")));
        for (String count : List.of("Chant 11 times", "Chant 21 times", "Chant 108 times", "Chant once")) {
            home.tap(home.home().button(count));
            // Several mantras can have counts, so look only along the first one's row.
            assertTrue("Only " + count + " should be selected", home.becomesTrue(3, () -> {
                Nodes page = home.home();
                double row = page.button(count).y();
                return page.where(n -> n.label().startsWith("Chant ") && n.isSelected() && Math.abs(n.y() - row) < 5)
                        .labels().equals(List.of(count));
            }));
        }
    }

    @Test
    public void TC4035_Verify_See_More_Opens_The_Deitys_Mantras() {
        home.top();
        tapMantraDeity("Shiva");
        home.open("See more Shiva mantras", page -> home.mantraCard(page).button("See more Shiva mantras ›"));
        boolean opened = home.becomesTrue(8, () -> home.onDisplay().first(n -> n.y() < 110
                && (n.isText() ? n.label() : n.type().equals("NavigationBar") ? n.id() : "").contains("Shiva")) != null);
        home.top();
        tapMantraDeity("Popular");
        assertTrue("The Shiva page should open", opened);
    }

    @Test
    public void TC4036_Verify_300_Mantras_Opens_Music() {
        home.top();
        home.open("300+ mantras", page -> page.button("More mantras, 300 plus"));
        assertTrue("Music should open", home.opensTab("Music"));
    }

    // ---- Sankalpa ----

    @Test
    public void TC4040_Verify_Sankalpa_Opens_And_Back_Returns_To_The_Same_Place() {
        home.top();
        Node card = home.open("Sankalpa", this::sankalpa);
        assertTrue("Sankalpa should open", home.becomesTrue(10, this::isSankalpaOpen));
        backFromSankalpa();
        assertTrue("Back should close Sankalpa", home.becomesTrue(6, () -> !isSankalpaOpen()));
        assertSamePlace(card, this::sankalpa);
    }

    // ---- Popular videos ----

    @Test
    public void TC4050_Verify_Last_Video_Tile_Opens_Feed() {
        home.top();
        Node video = home.show(this::wholeVideo);
        assertNotNull("Popular videos should show a video", video);
        int videos = home.home().where(n -> n.isButton() && n.label().startsWith("Video by")).size();
        assertTrue("At least 3 videos should show, was " + videos, videos >= 3);
        for (int i = 0; i < 8 && lastTile(home.home()) == null; i++) {
            home.drag(home.width() - 45, video.centerY(), 40, video.centerY(), true);
        }
        assertNotNull("The last tile should be reachable", lastTile(home.home()));
        home.tap(lastTile(home.home()));
        assertTrue("The last tile should open Feed", home.opensTab("Feed"));
    }

    @Test
    public void TC4051_Verify_Tapped_Video_Is_First_In_Feed() {
        home.top();
        String author = home.open("A video", this::wholeVideo).label().replace("Video by ", "");
        assertTrue("Feed should open", home.opensTab("Feed"));
        assertTrue("Feed should start with the video by " + author, home.becomesTrue(8, () -> home.onDisplay()
                .first(n -> n.isText() && n.y() > 200 && n.y() < 300 && n.label().contains(author)) != null));
    }

    @Test
    public void TC4052_Verify_Open_Feed_Opens_Feed() {
        home.top();
        home.open("Open Feed", page -> page.button("Open Feed"));
        assertTrue("Feed should open", home.opensTab("Feed"));
    }

    @Test
    public void TC4053_Verify_Video_Preview_Starts_Muted_And_Sound_Toggles() {
        home.top();
        home.show(this::wholeVideo);
        assertTrue("A muted preview should start", home.becomesTrue(12, () -> home.home().button("Unmute") != null));
        home.tap(home.home().button("Unmute"));
        assertTrue("Sound should turn on", home.becomesTrue(5, () -> home.home().button("Mute") != null));
        home.tap(home.home().button("Mute"));
        assertTrue("Sound should turn off", home.becomesTrue(5, () -> home.home().button("Unmute") != null));
    }

    // ---- Temples near you ----

    @Test
    public void TC4060_Verify_Three_Nearest_Temples_In_Panchangs_City() {
        Nodes page = home.top();
        List<Temple> temples = temples(page);
        assertEquals("Temples: " + temples, 3, temples.size());
        assertNearestFirst(temples);
        assertTrue("All should be within 5 km: " + temples, temples.get(2).metres() <= 5000);
        assertTrue("The card should name " + home.city(), home.templesCard(page).textLike(".* · ").label().startsWith(home.city()));
    }

    @Test
    public void TC4061_Verify_Temple_Deity_Filters() {
        home.top();
        home.show(templeDeity("Shiva"));
        List<Temple> unfiltered = temples(home.home());
        for (String deity : DEITIES) {
            home.open(deity, templeDeity(deity));
            assertTrue(deity + " should show temples or say there are none", home.becomesTrue(8, () -> {
                Nodes page = home.home();
                return templeDeity(deity).apply(page).isSelected()
                        && (!temples(page).isEmpty() || page.first(n -> n.label().equals("No " + deity + " temples within 5 km")) != null);
            }));
            home.pause(1500);
            Nodes page = home.home();
            assertEquals("Selected deity", List.of(deity), DEITIES.stream().filter(d -> templeDeity(d).apply(page).isSelected()).toList());
            assertNearestFirst(temples(page));
        }
        home.open("Devi", templeDeity("Devi"));
        assertTrue("A second tap should bring the first list back", home.becomesTrue(6, () -> temples(home.home()).equals(unfiltered)));
    }

    @Test
    public void TC4062_Verify_More_Temple_Deities_Filters() {
        home.top();
        home.open("More deities", templeDeity("More"));
        assertTrue("The Deities sheet should open", home.becomesTrue(6, () -> home.screen().first(n -> n.label().equals("Deities")) != null));
        home.pause(1000);
        Nodes sheet = home.onDisplay();    // the Mantra card, scrolled away, has deities of the same names
        for (String deity : List.of("Hanuman", "Krishna", "Rama", "Murugan", "Ayyappa", "Narasimha", "Shani", "Other")) {
            assertNotNull(deity + " should be on the sheet", sheet.button(deity));
        }
        home.tap(sheet.button("Hanuman"));
        assertTrue("Hanuman should be selected", home.becomesTrue(6, () -> templeDeity("Hanuman").apply(home.home()).isSelected()));
        home.open("Hanuman", templeDeity("Hanuman"));
    }

    @Test
    public void TC4063_Verify_Temple_Opens_And_Back_Returns_Home() {
        home.top();
        String temple = home.open("A temple", page -> home.templesCard(page).buttonLike(TEMPLE.pattern())).label().split(", ")[0];
        assertTrue(temple + "'s page should open", home.becomesTrue(12, () -> home.screen().id("common.back") != null
                && home.onDisplay().first(n -> n.isText() && n.label().startsWith(temple) && n.y() > 200 && n.y() < 260) != null));
        home.tap(home.screen().id("common.back"));
        assertGone("common.back", "Back should close the temple's page");
    }

    @Test
    public void TC4064_Verify_Directions_Opens_Maps_On_The_Temple() {
        home.top();
        String temple = home.open("Directions", page -> page.buttonLike("Directions to .*")).label().replace("Directions to ", "");
        try {
            assertTrue("A maps app should open", home.becomesTrue(25, () -> !home.bundleId().equals(home.activeApp().get("bundleId"))));
            assertTrue("Maps should show " + temple, home.becomesTrue(15, () ->
                    String.join(" ", home.screen().labels()).replace("\n", " ").contains(temple)));
        } finally {
            Object maps = home.activeApp().get("bundleId");
            if (!home.bundleId().equals(maps)) {
                driver.terminateApp(maps.toString());
            }
            driver.activateApp(home.bundleId());
        }
    }

    // ---- Temple Posts ----

    @Test
    public void TC4070_Verify_Temple_Post_Opens_Full_Screen_And_Back_Returns_To_The_Same_Place() {
        home.top();
        Node post = home.open("A temple post", this::templePost);
        String temple = post.label().replace("Video from ", "");
        String start = temple.substring(0, Math.min(20, temple.length()));
        assertTrue("The post should open full screen", home.becomesTrue(10, () -> home.screen().id("immersive.back") != null));
        boolean sameTemple = home.becomesTrue(6, () -> home.onDisplay().first(n -> n.label().startsWith(start) && n.y() > 600) != null);
        home.tap(home.screen().id("immersive.back"));
        assertGone("immersive.back", "Back should close the post");
        assertTrue("The post should be from " + temple, sameTemple);
        assertSamePlace(post, this::templePost);
    }

    @Test
    public void TC4071_Verify_Temple_Feed_Opens_Temple_Posts() {
        home.top();
        home.open("Temple feed", page -> page.button("See all temple posts"));
        assertTrue("Temple posts should open in Feed or full screen", home.becomesTrue(8, () ->
                home.screen().id("immersive.back") != null || "Feed".equals(home.currentTab())));
    }

    // ---- Live Darshan ----

    @Test
    public void TC4080_Verify_Live_Streams_Are_Most_Watched_First() {
        Nodes page = home.top();
        List<Double> viewers = new ArrayList<>();
        for (Node stream : home.liveCard(page).where(Node::isButton)) {
            Matcher m = WATCHING.matcher(stream.label());
            if (m.find()) {
                String unit = (m.group(1) != null ? m.group(2) : m.group(4)).toLowerCase(Locale.ENGLISH);
                viewers.add(Double.parseDouble(m.group(1) != null ? m.group(1) : m.group(3)) * (unit.equals("k") ? 1e3 : unit.equals("m") ? 1e6 : 1));
            }
        }
        Assume.assumeFalse("No temple is live on this backend right now", viewers.isEmpty());
        assertTrue("1 to 4 streams should show, was " + viewers.size(), viewers.size() <= 4);
        assertEquals("Streams should be most watched first", viewers.stream().sorted(Comparator.reverseOrder()).toList(), viewers);
        Node total = page.buttonLike("\\d+ live now");
        assertTrue("The total should cover the streams shown", total == null || Integer.parseInt(total.label().split(" ")[0]) >= viewers.size());
    }

    @Test
    public void TC4081_Verify_Live_Stream_Opens_And_Back_Returns_Home() {
        home.top();
        Assume.assumeNotNull(home.home().buttonLike("Watch .* live"));
        home.open("The large stream", page -> page.buttonLike("Watch .* live"));
        assertTrue("The player should load", home.becomesTrue(20, this::isPlayerOpen));
        home.tap(home.onDisplay().first(n -> n.id().equals("chevron.backward") && n.label().equals("Back")));
        assertTrue("Back should close the player", home.becomesTrue(8, () -> !isPlayerOpen()));
    }

    @Test
    public void TC4082_Verify_Live_Now_Opens_Feed_On_Live() {
        home.top();
        Assume.assumeNotNull(home.home().buttonLike("\\d+ live now"));
        home.open("Live now", page -> page.buttonLike("\\d+ live now"));
        assertTrue("Feed should show live streams", home.becomesTrue(12, () ->
                home.screen().first(n -> n.label().matches(".*, LIVE, [\\d.kK]+ viewers.*")) != null));
        assertEquals("Open tab", "Feed", home.currentTab());
    }

    // ---- Songs ----

    @Test
    public void TC4090_Verify_Song_Of_The_Day_Plays_On_Home() {
        home.top();
        String song = home.open("The song of the day", page -> home.songsCard(page)
                .first(n -> n.isButton() && n.label().startsWith("Play ") && n.h() > 100)).label().substring(5);
        assertTrue("The mini player should show " + song, home.miniPlayerShows(song));
        assertEquals("Playing should stay on Home", "Home", home.currentTab());
    }

    @Test
    public void TC4091_Verify_Each_Mood_Shows_Its_Own_Songs() {
        home.top();
        List<String> moods = List.of("Calm", "Festive", "Evening", "Morning");
        Set<List<String>> lists = new HashSet<>();
        for (String mood : moods) {
            home.open(mood, page -> home.songsCard(page).button(mood));
            home.pause(1500);
            Nodes page = home.home();
            assertEquals("Selected mood", List.of(mood), moods.stream().filter(m -> home.songsCard(page).button(m).isSelected()).toList());
            assertEquals(mood + " songs: " + home.songs(page), 3, home.songs(page).size());
            lists.add(home.songs(page));
        }
        assertEquals("Each mood should show its own songs: " + lists, moods.size(), lists.size());
    }

    @Test
    public void TC4092_Verify_A_Second_Song_Replaces_The_First() {
        home.top();
        home.show(page -> home.songsCard(page).button("Morning"));
        List<String> songs = home.songs(home.home());
        for (String song : songs.subList(0, 2)) {
            home.open(song, page -> home.songsCard(page).first(n -> n.isButton() && n.label().equals("Play " + song) && n.h() < 100));
            assertTrue("The mini player should show " + song, home.miniPlayerShows(song));
        }
        assertEquals("Mini players", 1, home.screen().where(n -> n.id().equals("miniPlayer.open")).size());
    }

    @Test
    public void TC4093_Verify_All_Songs_Opens_Music() {
        home.top();
        home.open("All songs", page -> page.button("All songs"));
        assertTrue("Music should open", home.opensTab("Music"));
    }

    // ---- Request a feature: never sends one ----

    @Test
    public void TC4100_Verify_Empty_Request_Is_Not_Sent() {
        home.top();
        home.tapSend();
        assertRequestRefused();
    }

    @Test
    public void TC4101_Verify_Request_Of_Only_Spaces_Is_Not_Sent() {
        home.top();
        home.openFeatureBox();
        home.pressKeys("space", "space", "space", "space", "space");
        String typed = home.featureBox(home.home()).value();
        home.closeKeyboard();
        try {
            // Only spaces may ever reach Send: anything else would go to the real team.
            assertTrue("The box should hold only spaces, was '" + typed + "'", !typed.isEmpty() && typed.isBlank());
            home.pause(3000);
            home.tapSend();
            assertRequestRefused();
        } finally {
            home.clearFeatureBox();
        }
    }

    @Test
    public void TC4103_Verify_Keyboard_Does_Not_Hide_The_Request_Box() {
        home.top();
        home.openFeatureBox();
        try {
            home.pressKeys("t", "e", "s", "t");
            Node box = home.featureBox(home.home());
            Node close = home.keyboardClose();
            assertNotNull("The keyboard should have a Close button", close);
            assertTrue("The box should end above the keyboard", box.y() + box.h() <= close.y() + 2);
            home.closeKeyboard();
            assertFalse("Close should hide the keyboard", home.isKeyboardOpen());
            assertEquals("Close should keep the text", "test", home.featureBox(home.home()).value().toLowerCase(Locale.ENGLISH));
        } finally {
            home.clearFeatureBox();
        }
    }

    // ---- Coming soon ----

    @Test
    public void TC4110_Verify_Coming_Soon_Tiles_Open_Nothing() {
        // The backend decides which tiles there are, and which have arrived and open something.
        List<String> tiles = home.top().labels().stream().filter(label -> label.matches(".+, SOON")).distinct().toList();
        assertFalse("Tiles should be marked SOON", tiles.isEmpty());
        for (String tile : tiles) {
            home.open(tile, page -> page.first(n -> n.label().equals(tile)));
            home.pause(800);
            assertEquals("The app should stay open", home.bundleId(), home.activeApp().get("bundleId"));
            assertNull(tile + " should open nothing", home.screen().id("BackButton"));
        }
    }

    // ---- whole screen ----

    @Test
    public void TC4120_Verify_Tabs_Keep_Homes_Place_And_A_Second_Tap_Goes_To_The_Top() {
        home.top();
        Function<Nodes, Node> temples = page -> page.text("Temples near you");
        Node before = home.show(temples);
        for (String tab : List.of("Feed", "Explore", "Music", "Home")) {
            home.tapTab(tab);
            assertTrue(tab + " should open", home.opensTab(tab));
        }
        assertSamePlace(before, temples);
        home.tapTab("Home");
        assertTrue("A second tap should go to the top", home.becomesTrue(4, () -> Math.abs(home.home().id("home.apps").y() - 50) < 8));
    }

    @Test
    public void TC4121_Verify_Home_Keeps_Its_Place_In_The_Background() {
        home.top();
        Function<Nodes, Node> songs = page -> page.text("Songs");
        Node before = home.show(songs);
        Object process = home.activeApp().get("pid");
        driver.runAppInBackground(Duration.ofSeconds(10));
        home.pause(2000);
        assertEquals("The app should come back without restarting", process, home.activeApp().get("pid"));
        assertSamePlace(before, songs);
    }

    @Test
    public void TC4123_Verify_Double_Tap_Opens_One_Page() {
        home.top();
        Node card = home.show(this::sankalpa);
        driver.executeScript("mobile: doubleTap", Map.of("x", card.centerX(), "y", card.centerY()));
        assertTrue("Sankalpa should open", home.becomesTrue(8, this::isSankalpaOpen));
        home.pause(1500);
        backFromSankalpa();
        home.pause(1500);
        assertFalse("One Back should be enough", isSankalpaOpen());
    }

    @Test
    public void TC4124_Verify_Every_Card_Shows_In_Dark_Mode() {
        List<String> cards = List.of("Mantra", "Popular videos", "Temples near you", "Live Darshan", "Songs", "Request a feature");
        Nodes light = home.top();
        Object before = ((Map<?, ?>) driver.executeScript("mobile: getAppearance")).get("style");
        try {
            driver.executeScript("mobile: setAppearance", Map.of("style", "dark"));
            home.pause(2000);
            Nodes dark = home.top();
            for (String card : cards) {
                assertTrue(card + " should show in dark mode", light.text(card) == null || dark.text(card) != null);
            }
        } finally {
            driver.executeScript("mobile: setAppearance", Map.of("style", before));
        }
    }

    @Test
    public void TC4125_Verify_Home_Stays_Upright_When_The_Phone_Turns() {
        home.top();
        try {
            driver.rotate(ScreenOrientation.LANDSCAPE);
        } catch (WebDriverException refused) {
            // The app does not turn, which is what this test wants.
        }
        home.pause(1500);
        int width = driver.manage().window().getSize().getWidth();
        Node apps = home.home().id("home.apps");
        try {
            driver.rotate(ScreenOrientation.PORTRAIT);
        } catch (WebDriverException refused) {
            // Already upright.
        }
        assertEquals("Screen width", home.width(), width);
        assertTrue("The Apps button should stay in the top left", apps != null && apps.x() < 20);
    }

    @Test
    public void TC4128_Verify_No_Private_Details_On_Home() {
        Pattern secret = Pattern.compile("[\\w.]+@[\\w-]+\\.\\w+|(?<!\\d)(\\+91)?[6-9]\\d{9}(?!\\d)|eyJ[\\w-]{10}");
        long found = home.top().stream().filter(n -> secret.matcher(n.label() + " " + n.value()).find()).count();
        assertEquals("Texts with a phone number, email address or token", 0, found);
    }

    @Test
    public void TC4132_Verify_No_New_Crash_Report() {
        Assume.assumeFalse("Crash reports are read from a physical iPhone", DeviceControl.isSimulator());
        Set<String> crashes = new HashSet<>(crashReports());
        crashes.removeAll(crashesBefore);
        assertTrue("New crash reports: " + crashes, crashes.isEmpty());
    }

    // ---- finding things on the cards ----

    private Node firstMantra(Nodes page) {
        return home.mantraCard(page).first(n -> n.id().equals("play.fill") && n.label().startsWith("Play "));
    }

    private Node openMoreMantraDeities() {
        Node more = home.open("More deities", page -> home.mantraCard(page).button("More"));
        assertTrue("The deity list should open", home.becomesTrue(6, () ->
                home.onDisplay().first(n -> n.label().equals("Sheet Grabber") || n.label().equals("Cancel")) != null));
        home.pause(1000);
        return more;
    }

    /** The deity rows span the sheet, and are not on Home behind it. */
    private List<String> sheetRows(Set<String> onHome) {
        return home.onDisplay().where(n -> n.isButton() && n.w() > 250 && !n.label().isEmpty()
                && !onHome.contains(n.label()) && !n.label().equals("Sheet Grabber")).labels();
    }

    private void tapMantraDeity(String deity) {
        home.open(deity, page -> home.mantraCard(page).button(deity));
        home.pause(1500);
    }

    private Function<Nodes, Node> templeDeity(String deity) {
        return page -> home.templesCard(page).button(deity);
    }

    private Node sankalpa(Nodes page) {
        return page.buttonLike("DAILY GUIDANCE.*");
    }

    private boolean isSankalpaOpen() {
        return home.screen().first(n -> n.label().equals("My Sankalpas")) != null;
    }

    private void backFromSankalpa() {
        home.tap(home.screen().first(n -> n.id().equals("chevron.backward") && n.label().equals("Back")));
    }

    /** The video row keeps its sideways position, so its first tile can be off screen. */
    private Node wholeVideo(Nodes page) {
        return page.first(n -> n.isButton() && n.label().startsWith("Video by") && n.x() >= 0 && n.x() + n.w() <= home.width());
    }

    private Node lastTile(Nodes page) {
        return page.first(n -> n.label().contains("See all posts in Feed") && n.x() + n.w() <= home.width() + 5);
    }

    private Node templePost(Nodes page) {
        return page.buttonLike("Video from .*");
    }

    private boolean isPlayerOpen() {
        return home.screen().first(n -> n.label().matches("Watch on YouTube|Pause video|Play video")) != null;
    }

    private Node tithi(Nodes page) {
        return page.first(n -> n.label().matches(".*MASA, .+ · (Krishna|Shukla).*"));
    }

    private List<Temple> temples(Nodes page) {
        List<Temple> temples = new ArrayList<>();
        for (Node node : home.templesCard(page).where(Node::isButton)) {
            Matcher m = TEMPLE.matcher(node.label());
            if (m.matches()) {
                temples.add(new Temple(m.group(1).split(", ")[0], Double.parseDouble(m.group(2)) * (m.group(3).equals("km") ? 1000 : 1)));
            }
        }
        return temples;
    }

    private List<Timing> timings(Nodes page) {
        List<Timing> timings = new ArrayList<>();
        for (Node node : page) {
            Matcher m = TIMING.matcher(node.label());
            if (m.matches()) {
                Timing timing = new Timing(minutes(LocalTime.parse(m.group(1), CLOCK)), minutes(LocalTime.parse(m.group(2), CLOCK)),
                        m.group(3), m.group(4).equals("good time"), m.group(5) != null);
                if (!timings.contains(timing)) {
                    timings.add(timing);
                }
            }
        }
        return timings;
    }

    // ---- shared checks ----

    private void assertGone(String id, String message) {
        assertTrue(message, home.becomesTrue(6, () -> home.screen().id(id) == null));
    }

    private void assertSamePlace(Node before, Function<Nodes, Node> find) {
        home.pause(1000);
        assertEquals("Home should be where it was left", before.y(), find.apply(home.home()).y(), 5);
    }

    private void assertNearestFirst(List<Temple> temples) {
        assertEquals("Temples should be nearest first", temples.stream().sorted(Comparator.comparingDouble(Temple::metres)).toList(), temples);
    }

    private void assertRequestRefused() {
        assertTrue("\"Write your idea first\" should show", home.becomesTrue(3, () ->
                home.screen().first(n -> n.label().equals("Write your idea first")) != null));
        assertNull("Nothing should be sent", home.screen().first(n -> n.label().startsWith("Thank you!")));
    }

    private void assertTimingsMatchTheSun(List<Timing> timings, LocalDate date) {
        sunTimings(date).forEach((name, expected) -> {
            Timing shown = timings.stream().filter(t -> t.name().equals(name)).findFirst().orElse(null);
            assertNotNull(name + " should be listed", shown);
            assertEquals(name + " start", expected[0], shown.start(), MINUTES_OFF);
            assertEquals(name + " end", expected[1], shown.end(), MINUTES_OFF);
        });
    }

    private void assumeInBengaluru() {
        String city = home.city();
        Assume.assumeTrue("The expected times and places are for Bengaluru; this phone is in " + city, city.matches("Bengaluru|Jayanagar.*"));
    }

    // ---- clock and sun ----

    private OffsetDateTime phoneTime() {
        return OffsetDateTime.parse(driver.getDeviceTime());
    }

    private LocalDate today() {
        return phoneTime().toLocalDate();
    }

    private static int minutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    private static String clock(int minutes) {
        return LocalTime.of(minutes / 60, minutes % 60).format(CLOCK);
    }

    /** Rahu, Gulika, Yama and Abhijit worked out from Bengaluru's sunrise and sunset (NOAA equations), as minutes
     * after midnight: an answer neither the app nor the Panchang service had a part in. */
    private static Map<String, double[]> sunTimings(LocalDate date) {
        double latitude = Math.toRadians(12.97);
        double g = 2 * Math.PI / 365 * (date.getDayOfYear() - 1);
        double equationOfTime = 229.18 * (.000075 + .001868 * Math.cos(g) - .032077 * Math.sin(g)
                - .014615 * Math.cos(2 * g) - .040849 * Math.sin(2 * g));
        double declination = .006918 - .399912 * Math.cos(g) + .070257 * Math.sin(g) - .006758 * Math.cos(2 * g)
                + .000907 * Math.sin(2 * g);
        double halfDay = 4 * Math.toDegrees(Math.acos(Math.cos(Math.toRadians(90.833)) / (Math.cos(latitude) * Math.cos(declination))
                - Math.tan(latitude) * Math.tan(declination)));
        double noon = 720 - 4 * 77.59 - equationOfTime + 330;
        double sunrise = noon - halfDay;
        double eighth = halfDay / 4;
        double muhurta = halfDay * 2 / 15;
        int weekday = date.getDayOfWeek().getValue() % 7;    // Sunday = 0
        Map<String, double[]> timings = new TreeMap<>();
        Map.of("Rahu Kalam", new int[]{8, 2, 7, 5, 6, 4, 3}, "Gulika Kalam", new int[]{7, 6, 5, 4, 3, 2, 1},
                "Yama Gandam", new int[]{5, 4, 3, 2, 1, 7, 6}).forEach((name, eighths) -> timings.put(name,
                new double[]{sunrise + (eighths[weekday] - 1) * eighth, sunrise + eighths[weekday] * eighth}));
        timings.put("Abhijit Muhurta", new double[]{sunrise + 7 * muhurta, sunrise + 8 * muhurta});
        return timings;
    }

    // ---- crash reports ----

    private static Set<String> crashReports() {
        if (DeviceControl.isSimulator()) {
            return Set.of();
        }
        try {
            Process process = new ProcessBuilder("xcrun", "devicectl", "device", "info", "files", "--device",
                    System.getProperty("appium.udid"), "--domain-type", "systemCrashLogs").redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes());
            assertEquals("Crash reports could not be read", 0, process.waitFor());
            Set<String> reports = new HashSet<>();
            Matcher name = Pattern.compile("\\S*Aikyam\\S*\\.ips").matcher(output);
            while (name.find()) {
                reports.add(name.group());
            }
            return reports;
        } catch (java.io.IOException | InterruptedException e) {
            throw new IllegalStateException("Crash reports could not be read", e);
        }
    }
}
