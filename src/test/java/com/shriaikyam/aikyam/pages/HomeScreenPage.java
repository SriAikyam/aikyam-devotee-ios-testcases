package com.shriaikyam.aikyam.pages;

import io.appium.java_client.AppiumBy;
import io.appium.java_client.ios.IOSDriver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.interactions.Pause;
import org.openqa.selenium.interactions.PointerInput;
import org.openqa.selenium.interactions.Sequence;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The whole Home tab, read as snapshots of the page source rather than element by element: most checks
 * compare several cards at one moment (order, selection, position), and one snapshot takes about half a second.
 *
 * <p>English labels: the Home cards carry no accessibilityIdentifiers yet.
 */
public class HomeScreenPage extends BasePage {

    /** One element with its frame in points. */
    public record Node(String type, String id, String label, String value, double x, double y, double w, double h) {
        public boolean isButton() {
            return type.equals("Button");
        }

        public boolean isText() {
            return type.equals("StaticText");
        }

        public boolean isTextBox() {
            return type.equals("TextView") || type.equals("TextField");
        }

        /** SwiftUI reports the .isSelected trait as the value "1". */
        public boolean isSelected() {
            return "1".equals(value);
        }

        public double centerX() {
            return x + w / 2;
        }

        public double centerY() {
            return y + h / 2;
        }
    }

    /** Elements in document order, with the few lookups the tests need. */
    public static class Nodes extends ArrayList<Node> {
        public Nodes where(Predicate<Node> test) {
            Nodes found = new Nodes();
            forEach(node -> {
                if (test.test(node)) {
                    found.add(node);
                }
            });
            return found;
        }

        public Node first(Predicate<Node> test) {
            return stream().filter(test).findFirst().orElse(null);
        }

        public Node button(String label) {
            return first(n -> n.isButton() && n.label().equals(label));
        }

        public Node buttonLike(String regex) {
            return first(n -> n.isButton() && n.label().matches(regex));
        }

        public Node text(String label) {
            return first(n -> n.isText() && n.label().equals(label));
        }

        public Node textLike(String regex) {
            return first(n -> n.isText() && n.label().matches(regex));
        }

        public Node id(String id) {
            return first(n -> n.id().equals(id));
        }

        /** What lies between two card titles. A missing end title means "to the end of Home". */
        public Nodes between(Node start, Node end) {
            if (start == null) {
                return new Nodes();
            }
            return where(n -> n.y() >= start.y() - 5 && (end == null || n.y() < end.y() - 5));
        }

        public List<String> labels() {
            return stream().map(Node::label).filter(label -> !label.isEmpty()).toList();
        }
    }

    private static final int MARGIN_X = 7;
    private static final int TOP = 110;
    private static final int BOTTOM_BARS = 122;
    private static final String SEARCH_BOX = "explore.location.search";
    private static final By FEATURE_BOX = AppiumBy.iOSNsPredicateString(
            "type IN {'XCUIElementTypeTextView', 'XCUIElementTypeTextField'} AND NOT (name BEGINSWITH 'explore')");

    private final int width;
    private final int height;

    public HomeScreenPage(IOSDriver driver) {
        super(driver);
        width = driver.manage().window().getSize().getWidth();
        height = driver.manage().window().getSize().getHeight();
        // Working out visibility for every element makes one read of Home take 20 s instead of half a second.
        driver.setSetting("pageSourceExcludedAttributes",
                "visible,accessible,enabled,index,traits,minValue,maxValue,placeholderValue");
        driver.setSetting("waitForIdleTimeout", 0);
        driver.setSetting("animationCoolOffTimeout", 0);
    }

    public int width() {
        return width;
    }

    // ---- reading ----

    public Nodes screen() {
        return flatten(root());
    }

    /** What is really on the display: every tab stays mounted, off to the side or below. */
    public Nodes onDisplay() {
        return screen().where(n -> n.centerX() >= 0 && n.centerX() <= width && n.centerY() >= 0 && n.centerY() <= height);
    }

    /** Only Home's own scroll view: the other tabs stay mounted and share labels such as "Posts". */
    public Nodes home() {
        return scrollViewWith(n -> n.id().equals("home.apps"));
    }

    /** What "+11 More" opens on Mantras and Temples near you. Empty while it is closed. */
    public Nodes deitySheet() {
        return scrollViewWith(n -> n.isText() && n.label().equals("Deities"));
    }

    private Nodes scrollViewWith(Predicate<Node> marker) {
        NodeList scrollViews = root().getElementsByTagName("XCUIElementTypeScrollView");
        Nodes found = new Nodes();
        for (int i = 0; i < scrollViews.getLength(); i++) {
            Nodes candidate = flatten((Element) scrollViews.item(i));
            if (candidate.first(marker) != null) {
                found = candidate;
            }
        }
        return found;
    }

    private Element root() {
        try {
            return DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new InputSource(new StringReader(driver.getPageSource()))).getDocumentElement();
        } catch (Exception e) {
            throw new IllegalStateException("The page source could not be read", e);
        }
    }

    private static Nodes flatten(Element root) {
        Nodes nodes = new Nodes();
        NodeList all = root.getElementsByTagName("*");
        for (int i = 0; i < all.getLength(); i++) {
            Element e = (Element) all.item(i);
            if (e.hasAttribute("x")) {
                nodes.add(new Node(e.getTagName().replace("XCUIElementType", ""), e.getAttribute("name"),
                        e.getAttribute("label"), e.getAttribute("value"), number(e, "x"), number(e, "y"),
                        number(e, "width"), number(e, "height")));
            }
        }
        return nodes;
    }

    private static double number(Element element, String attribute) {
        return Double.parseDouble(element.getAttribute(attribute));
    }

    /** Polls until the supplier gives something other than null or false; returns null on timeout. */
    public <T> T await(int seconds, Supplier<T> supplier) {
        long end = System.currentTimeMillis() + seconds * 1000L;
        while (true) {
            T result = null;
            try {
                result = supplier.get();
            } catch (NullPointerException stillLoading) {
                // The element the supplier builds on is not there yet.
            }
            if (result != null && !Boolean.FALSE.equals(result)) {
                return result;
            }
            if (System.currentTimeMillis() > end) {
                return null;
            }
            pause(400);
        }
    }

    public boolean becomesTrue(int seconds, Supplier<Boolean> condition) {
        return await(seconds, condition) != null;
    }

    public void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- touching ----

    public void tap(Node node) {
        tapPoint((int) node.centerX(), (int) node.centerY());
    }

    public void drag(double fromX, double fromY, double toX, double toY, boolean fling) {
        PointerInput finger = new PointerInput(PointerInput.Kind.TOUCH, "finger");
        Sequence drag = new Sequence(finger, 0)
                .addAction(finger.createPointerMove(Duration.ZERO, PointerInput.Origin.viewport(), (int) fromX, (int) fromY))
                .addAction(finger.createPointerDown(PointerInput.MouseButton.LEFT.asArg()))
                .addAction(finger.createPointerMove(Duration.ofMillis(fling ? 150 : 450), PointerInput.Origin.viewport(), (int) toX, (int) toY));
        if (!fling) {
            drag.addAction(new Pause(finger, Duration.ofMillis(200)));    // stops the list gliding on
        }
        driver.perform(Collections.singletonList(drag.addAction(finger.createPointerUp(PointerInput.MouseButton.LEFT.asArg()))));
        pause(fling ? 1200 : 350);
    }

    /** Scrolls Home, and the row the element is in, until it is clear of the bars and still. Null if Home does not have it. */
    public Node show(Function<Nodes, Node> find) {
        int bottom = height - BOTTOM_BARS;
        for (int i = 0; i < 14; i++) {
            Node node = find.apply(home());
            if (node == null) {
                return null;
            }
            boolean tall = node.h() > bottom - TOP;
            if ((node.y() >= TOP && node.y() + node.h() <= bottom) || (tall && node.y() >= TOP - 5 && node.y() <= TOP + 60)) {
                Node again = find.apply(home());
                if (again == null || Math.abs(again.y() - node.y()) >= 1.5) {
                    continue;
                }
                if (again.centerX() > 0 && again.centerX() < width) {
                    return again;
                }
                // Off the side of a row of chips, which scrolls on its own.
                double toX = again.centerX() < 0 ? width * 0.8 : width * 0.2;
                drag(width - toX, again.centerY(), toX, again.centerY(), false);
                continue;
            }
            double off = (TOP + bottom) / 2.0 - node.centerY();
            double move = Math.max(-430, Math.min(430, tall ? TOP + 20 - node.y() : off));
            if (Math.abs(move) < 25) {
                move = move > 0 ? 25 : -25;
            }
            double from = move < 0 ? height * 0.79 : height * 0.25;
            drag(MARGIN_X, from, MARGIN_X, from + move, Math.abs(off) > 1300);
        }
        return find.apply(home());
    }

    /** Scrolls to the element and taps it; fails the test when Home does not have it. */
    public Node open(String what, Function<Nodes, Node> find) {
        Node node = show(find);
        if (node == null) {
            throw new AssertionError(what + " is not on Home");
        }
        tap(node);
        return node;
    }

    // ---- app and navigation ----

    /** Home, scrolled to the top, however the last test left the app. */
    public Nodes top() {
        for (int i = 0; i < 4; i++) {
            if (closeOverlay()) {
                continue;
            }
            Node tab = screen().id("tab.home");
            if (tab == null || tab.y() > height) {
                break;
            }
            tap(tab);
            pause(900);
            Nodes home = home();
            Node apps = home.id("home.apps");
            if (apps != null && Math.abs(apps.y() - 50) < 8 && "Home".equals(currentTab())) {
                return home;
            }
        }
        relaunch();
        return home();
    }

    /** Closes a sheet or full-screen page left open. */
    public boolean closeOverlay() {
        Nodes screen = onDisplay();
        for (Node close : new Node[]{screen.button("Cancel"), screen.id("immersive.back"), screen.id("apps.back"), screen.id("BackButton")}) {
            if (close != null) {
                tap(close);
                pause(900);
                return true;
            }
        }
        Node grabber = screen.first(n -> n.label().equals("Sheet Grabber"));
        if (grabber != null) {
            drag(width / 2.0, grabber.centerY() + 6, width / 2.0, height - 20, true);
        }
        return grabber != null;
    }

    /** The open tab is the one whose icon is filled: the tabs' own value is only "1 of 4". */
    public String currentTab() {
        Nodes screen = screen();
        return screen.id("home_filled") != null ? "Home" : screen.id("search_filled") != null ? "Explore"
                : screen.id("music_note_filled") != null ? "Music" : "Feed";
    }

    public boolean opensTab(String tab) {
        return becomesTrue(8, () -> currentTab().equals(tab));
    }

    public void tapTab(String tab) {
        tap(screen().id("tab." + tab.toLowerCase()));
    }

    public Map<?, ?> activeApp() {
        return (Map<?, ?>) driver.executeScript("mobile: activeAppInfo");
    }

    public String bundleId() {
        return System.getProperty("appium.bundleId", "com.shriaikyam.ikyam.dev");
    }

    public void relaunch() {
        driver.terminateApp(bundleId());
        driver.activateApp(bundleId());
        await(30, () -> home().id("home.apps"));
        pause(1000);
    }

    // ---- cards ----

    public Nodes mantraCard(Nodes home) {
        return home.between(home.text("Mantras"), home.text("Sankalpa"));
    }

    public Nodes sankalpaCard(Nodes home) {
        return home.between(home.text("Sankalpa"), home.text("Popular videos"));
    }

    public Nodes templesCard(Nodes home) {
        return home.between(home.text("Temples near you"), home.text("Temple Posts"));
    }

    public Nodes liveCard(Nodes home) {
        return home.between(home.text("Live Darshan"), home.text("Devotional Songs"));
    }

    public Nodes songsCard(Nodes home) {
        return home.between(home.text("Devotional Songs"), home.text("Request a feature"));
    }

    public List<String> mantras(Nodes home) {
        return mantraCard(home).where(n -> n.id().equals("play.fill") && n.label().startsWith("Play "))
                .stream().map(n -> n.label().substring(5)).toList();
    }

    public List<String> songs(Nodes home) {
        return songsCard(home).where(n -> n.isButton() && n.label().startsWith("Play ") && n.h() < 100)
                .stream().map(n -> n.label().substring(5)).toList();
    }

    /** The deity chips are the only tall buttons on their cards. */
    public List<String> selectedChips(Nodes card) {
        return card.where(n -> n.isButton() && n.isSelected() && n.h() > 70).labels();
    }

    /** Which deities the card offers depends on the backend's catalogue. */
    public List<String> mantraDeities(Nodes home) {
        return mantraCard(home).where(n -> n.isButton() && n.h() > 70 && !n.label().matches("Popular|More")).labels();
    }

    public Nodes showAllTimings() {
        Node showAll = show(home -> home.buttonLike("Show all \\d+ timings"));
        if (showAll != null) {
            tap(showAll);
            pause(1000);
        }
        return home();
    }

    // ---- location ----

    public String city() {
        return home().buttonLike(".*, Change location").label().replace(", Change location", "");
    }

    public void searchLocation(String place) {
        open("The city", home -> home.buttonLike(".*, Change location"));
        if (await(8, () -> screen().id(SEARCH_BOX)) == null) {
            throw new AssertionError("The Change location sheet did not open");
        }
        driver.findElement(AppiumBy.accessibilityId(SEARCH_BOX)).sendKeys(place);
    }

    public Node emptySearchMessage() {
        return await(10, () -> screen().id("explore.location.empty"));
    }

    public void pickLocation(String place) {
        searchLocation(place);
        Supplier<Node> suggestion = () -> screen().first(n -> n.id().equals("explore.location.suggestion") && n.label().startsWith(place + ","));
        if (await(10, suggestion) == null) {
            throw new AssertionError("No suggestion for " + place);
        }
        pause(1500);
        // On the name itself: the empty part of a row does not react.
        tapPoint(67, (int) suggestion.get().y() + 26);
        becomesTrue(8, () -> screen().id(SEARCH_BOX) == null);
        pause(1000);
        top();
    }

    public void useCurrentLocation() {
        top();
        open("The city", home -> home.buttonLike(".*, Change location"));
        Node current = await(8, () -> screen().id("location.useCurrent"));
        if (current == null) {
            throw new AssertionError("Get current location is not on the sheet");
        }
        tap(current);
        becomesTrue(10, () -> screen().id("location.useCurrent") == null);
        pause(2000);
        top();
    }

    // ---- music ----

    public Node miniPlayer() {
        return screen().id("miniPlayer.open");
    }

    public boolean miniPlayerShows(String title) {
        return becomesTrue(12, () -> miniPlayer().label().contains(title));
    }

    public void stopMusic() {
        Node stop = onDisplay().buttonLike("Stop .*");
        if (stop != null) {
            tap(stop);
            pause(1000);
        }
    }

    // ---- request a feature ----

    public Node featureBox(Nodes home) {
        Node title = home.text("Request a feature");
        return title == null ? null : home.first(n -> n.isTextBox() && n.y() > title.y());
    }

    public void openFeatureBox() {
        open("The request box", this::featureBox);
        pause(1800);
    }

    /** Real key taps. A third-party keyboard reports its keys at the wrong place, so the globe key switches to Apple's. */
    public void pressKeys(String... keys) {
        for (String key : keys) {
            Node found = null;
            for (int i = 0; i < 4 && found == null; i++) {
                found = onDisplay().first(n -> n.type().equals("Key") && n.label().equalsIgnoreCase(key) && n.y() > height / 2.0);
                if (found == null) {
                    tapPoint(41, height - 16);
                    pause(1200);
                }
            }
            if (found == null) {
                throw new AssertionError("Apple's keyboard did not open");
            }
            tap(found);
            pause(300);
        }
    }

    public boolean isKeyboardOpen() {
        return screen().first(n -> n.type().equals("Keyboard") && n.y() < height - 50) != null;
    }

    public Node keyboardClose() {
        return onDisplay().button("Close");
    }

    public void closeKeyboard() {
        Node close = keyboardClose();
        if (close != null) {
            tap(close);
            pause(800);
        }
    }

    public void clearFeatureBox() {
        top();
        show(this::featureBox);
        WebElement box = driver.findElement(FEATURE_BOX);
        box.clear();
        closeKeyboard();
    }

    public void tapSend() {
        open("Send request", home -> home.button("Send request"));
    }
}
