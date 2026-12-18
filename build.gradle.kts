import java.util.concurrent.TimeUnit
plugins {
    java
}

java {
    toolchain { languageVersion = JavaLanguageVersion.of(17) }
}

// Test sources contain Kannada (Stotragalu's title); don't depend on the JVM's default locale.
tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }

repositories {
    mavenCentral()
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("io.appium:java-client:9.4.0")
    testImplementation("org.seleniumhq.selenium:selenium-java:4.22.0")
}

// Simulator prerequisites for the Explore location tests (TC069/TC070). ExploreView only
// renders the location pill once location resolution lands (shouldShowLocationPill), and a
// freshly created simulator has neither the permission nor a fix - confirmed live: with
// neither, Explore shows no pill at all and both tests fail on a screen that is otherwise
// correct. Granting them here keeps the suite reproducible on any machine instead of
// depending on whatever state the simulator happens to be in.
//
// Best-effort: a remote/BrowserStack run has no local simulator, and a missing simctl must
// not fail the build - the two tests then fail on their own assertion, with the screen as
// evidence, which is the honest outcome.
/** The booted simulator's UDID, or null when none is booted / simctl is unavailable.
 * Replaces a hardcoded fallback UUID, which was one machine's simulator: anywhere else it
 * silently pointed simctl at a device that does not exist (Vinod's review). */
fun bootedSimulatorUdids(): List<String> = runCatching {
    val process = ProcessBuilder("xcrun", "simctl", "list", "devices", "booted", "-j")
        // stderr DISCARDed rather than merged and left undrained: a noisy simctl could
        // otherwise fill the pipe buffer and block us here (review finding 3).
        .redirectError(ProcessBuilder.Redirect.DISCARD)
        .start()
    if (!process.waitFor(20, TimeUnit.SECONDS)) {
        process.destroy()
        return@runCatching emptyList()
    }
    Regex("\"udid\"\\s*:\\s*\"([0-9A-F-]{36})\"")
        .findAll(process.inputStream.bufferedReader().readText())
        .map { it.groupValues[1] }
        .toList()
}.getOrElse { emptyList() }

fun Test.prepareSimulatorLocation() {
    doFirst {
        // No hardcoded fallback. An explicit -Dappium.udid always wins, so the grant cannot
        // land on a different simulator than Appium drives. Otherwise ask simctl what is
        // booted here - and if more than one is, skip rather than guess which Appium picks
        // (review finding 3).
        val explicitUdid = System.getProperty("appium.udid")
        val booted = if (explicitUdid != null) emptyList() else bootedSimulatorUdids()
        if (explicitUdid == null && booted.size > 1) {
            logger.lifecycle(
                "${booted.size} simulators are booted and no -Dappium.udid was given, so a " +
                    "location grant could land on the wrong one: skipping simctl location " +
                    "setup. Pass -Dappium.udid to choose."
            )
            return@doFirst
        }
        val udid = explicitUdid ?: booted.firstOrNull()
        val bundleId = System.getProperty("appium.bundleId") ?: "com.shriaikyam.ikyam.dev"
        // A simulator UDID is an uppercase hyphenated UUID; a real device's is not. simctl
        // cannot grant permissions or set a location on hardware, so say so once rather than
        // letting two silent failures leave the location tests without their prerequisite -
        // on a device, location comes from the real GPS and has to be arranged physically.
        // Skip for a remote grid too, not just a device: a BrowserStack run would otherwise
        // shell out to whatever simulator this Mac happens to have under the default UDID
        // (review finding 5).
        val serverUrl = System.getProperty("appium.serverUrl") ?: ""
        val isRemote = serverUrl.isNotEmpty() &&
            !serverUrl.contains("127.0.0.1") && !serverUrl.contains("localhost")
        // Evaluated against the RESOLVED udid, so the default-simulator fallback above still
        // gets its grant on a plain `./gradlew test`. An earlier version keyed this on
        // "was -Dappium.udid passed?", which made the fallback dead code and silently
        // skipped the grant on the default simulator (review finding 2 on re-review).
        // SECOND COPY of this rule. The other is DeviceControl.isSimulator() in
        // src/test/java/com/shriaikyam/aikyam/utils/ (added by the quarantine PR), which the
        // Assume-guarded cases use. Gradle cannot see the test classpath at configuration
        // time, so the duplication is deliberate - but a change to the UUID shape has to be
        // made in BOTH places, or one side silently disagrees (review).
        val isSimulator = udid != null &&
            Regex("^[0-9A-F]{8}(-[0-9A-F]{4}){3}-[0-9A-F]{12}$").matches(udid)
        if (isRemote || !isSimulator) {
            logger.lifecycle(
                "Not a local simulator (${udid ?: "no booted simulator found"}): skipping simctl location setup. Tests that assert a " +
                    "Bengaluru location (TC069/TC070) need the device to actually be there, " +
                    "or a simulated location set from Xcode."
            )
            return@doFirst
        }
        logger.lifecycle(
            "simctl location setup targeting $udid " +
                "(${if (explicitUdid != null) "from -Dappium.udid" else "the one booted simulator"})."
        )
        // Bengaluru: the test account's temples are seeded around it, so the map and the
        // nearby list both have content to assert on. Applies to every test task, not only
        // the location cases - TC070 is excluded from the suite (review nit).
        // ProcessBuilder rather than Gradle's exec: Project.exec is gone in Gradle 9, and
        // this needs no Gradle plumbing - it is two fire-and-forget simctl calls.
        listOf(
            listOf("xcrun", "simctl", "privacy", udid, "grant", "location-always", bundleId),
            listOf("xcrun", "simctl", "location", udid, "set", "12.9716,77.5946"),
        ).forEach { command ->
            runCatching {
                // waitFor with a bound: fire-and-forget let tests start before the grant
                // and the location fix had landed - the very race this helper exists to
                // close (review finding 4).
                val process = ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                    .start()
                if (!process.waitFor(20, TimeUnit.SECONDS)) {
                    process.destroy()
                    logger.lifecycle("simctl did not finish in 20s: ${command.joinToString(" ")}")
                }
            }
        }
    }
}

tasks.test {
    // 256m survived a 27-test smoke run but not the full suite: a 106-test run accumulates
    // page sources and per-test driver state until the forked JVM is killed. The 13 Oct full
    // run died at exit 137 (SIGKILL) after 41 tests, and every "NoSuchSessionException" /
    // "UnreachableBrowserException" after that point was the dying JVM, not the product.
    maxHeapSize = "2g"
    jvmArgs("-XX:MaxMetaspaceSize=512m", "-XX:+HeapDumpOnOutOfMemoryError")

    // Forward -Dappium.* from the Gradle command line into the forked test JVM. BaseTest
    // reads these with System.getProperty, and Gradle does not propagate its own JVM's
    // system properties to the fork - so without this, overriding the target package or
    // device silently has no effect and every run goes to the defaults.
    listOf(
        "appium.worker",
        "appium.bundleId",
        "appium.platformVersion",
        "appium.deviceName",
        "appium.serverUrl",
        "appium.udid",
        "appium.xcodeOrgId",
        "appium.wdaBundleId",
        "appium.wdaLocalPort",
        "appium.bstackApp",
        "appium.osVersion",
        "appium.bstackProject",
        "appium.bstackBuild",
        "appium.bstackSession",
        "appium.bstackLogin",
        "appium.templeAccount",
    ).forEach { key ->
        System.getProperty(key)?.let { value -> systemProperty(key, value) }
    }

    // Phase 4: when -Dappium.worker=N is supplied, this run is one shard of a parallel
    // execution and must not write into the shared, fixed result paths - two shards would
    // otherwise overwrite each other's JUnit XML and the run would look green while half
    // its results were lost. Absent the property nothing changes, so sequential runs keep
    // today's layout and regressionReport keeps working untouched.
    System.getProperty("appium.worker")?.let { worker ->
        val base = "parallel-results/worker-$worker"
        reports.junitXml.outputLocation.set(layout.buildDirectory.dir("$base/test-results"))
        reports.html.outputLocation.set(layout.buildDirectory.dir("$base/html"))
        binaryResultsDirectory.set(layout.buildDirectory.dir("$base/binary"))
    }

    prepareSimulatorLocation()

    finalizedBy("regressionReport")
}

// Build-gate smoke suite: only tests tagged @Category(P0.class). Same device/Appium
// properties as `test`, so e.g. -Dappium.udid=... works unchanged.
// NOTE: seven @Category(P0) cases are currently @Ignore'd - AppsTest TC081,
// MusicTest TC144, FeedJourneyTest TC180/TC181/TC182/TC186, and CommentsJourneyTest TC190
// - so this gate is seven cases narrower than the P0 annotations suggest. Each carries
// its reason; re-enabling is a one-line change. (Review: noted here as well as at p1Rest,
// since this is where someone checking the gate would look.)
tasks.register<Test>("p0Smoke") {
    group = "verification"
    description = "Runs the P0 smoke suite (tests tagged @Category(P0))."
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnit { includeCategories("com.shriaikyam.aikyam.categories.P0") }
    // 256m survived a 27-test smoke run but not the full suite: a 106-test run accumulates
    // page sources and per-test driver state until the forked JVM is killed. The 13 Oct full
    // run died at exit 137 (SIGKILL) after 41 tests, and every "NoSuchSessionException" /
    // "UnreachableBrowserException" after that point was the dying JVM, not the product.
    maxHeapSize = "2g"
    jvmArgs("-XX:MaxMetaspaceSize=512m", "-XX:+HeapDumpOnOutOfMemoryError")
    listOf("appium.worker", "appium.bundleId", "appium.platformVersion", "appium.deviceName",
        "appium.serverUrl", "appium.udid", "appium.xcodeOrgId", "appium.wdaBundleId", "appium.wdaLocalPort").forEach { key ->
        System.getProperty(key)?.let { value -> systemProperty(key, value) }
    }
    System.getProperty("appium.templeAccount")?.let { value -> systemProperty("appium.templeAccount", value) }

    prepareSimulatorLocation()
}

// Everything the P0 smoke gate does NOT cover - every test outside @Category(P0).
// Deliberately not a hardcoded count: the previous "79" went stale as cases were added
// and quarantined (review finding 4).
//
// Note for the smoke gate: seven @Category(P0) cases are currently @Ignore'd - AppsTest
// TC081, MusicTest TC144, FeedJourneyTest TC180/TC181/TC182/TC186, and CommentsJourneyTest
// TC190 - so the gate is seven cases narrower than the P0 annotations suggest. Each
// carries its reason; re-enabling is a one-line change.
// Exists because "run the rest" was otherwise only reachable by running all 106 and
// re-paying the ~14 min the gate already proved green. Same device/Appium properties as
// `test`, and it writes to its own results directory so a p1Rest run never overwrites a
// p0Smoke report.
tasks.register<Test>("p1Rest") {
    group = "verification"
    description = "Runs every test NOT tagged @Category(P0) - the non-smoke remainder."
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnit { excludeCategories("com.shriaikyam.aikyam.categories.P0") }
    maxHeapSize = "2g"
    jvmArgs("-XX:MaxMetaspaceSize=512m", "-XX:+HeapDumpOnOutOfMemoryError")
    reports.junitXml.outputLocation.set(layout.buildDirectory.dir("test-results/p1Rest"))
    reports.html.outputLocation.set(layout.buildDirectory.dir("reports/tests/p1Rest"))
    listOf("appium.worker", "appium.bundleId", "appium.platformVersion", "appium.deviceName",
        "appium.serverUrl", "appium.udid", "appium.xcodeOrgId", "appium.wdaBundleId", "appium.wdaLocalPort").forEach { key ->
        System.getProperty(key)?.let { value -> systemProperty(key, value) }
    }
    System.getProperty("appium.templeAccount")?.let { value -> systemProperty("appium.templeAccount", value) }

    prepareSimulatorLocation()
}

// One-command regression report: parses every TEST-*.xml JUnit result produced by the
// `test` task into a single module-wise HTML summary (pass/fail/skip counts, per-test
// failure reasons, and a link to the screenshot/page-source BaseTest's TestWatcher
// captured for that failure) so `./gradlew test` alone answers "what broke" without
// opening each class's result file individually.
tasks.register("regressionReport") {
    group = "verification"
    description = "Aggregates the test task's JUnit XML results into one HTML summary."

    val resultsDir = layout.buildDirectory.dir("test-results/test")
    val diagnosticsDir = layout.buildDirectory.dir("test-results/diagnostics")
    val reportFile = layout.buildDirectory.file("reports/regression-summary.html")

    inputs.dir(resultsDir).skipWhenEmpty(false)
    outputs.file(reportFile)

    doLast {
        val resultsDirFile = resultsDir.get().asFile
        val diagnosticsDirFile = diagnosticsDir.get().asFile
        val xmlFiles = (resultsDirFile.listFiles { f: File -> f.name.startsWith("TEST-") && f.name.endsWith(".xml") }
            ?: arrayOf()).sortedBy { it.name }

        val docFactory = javax.xml.parsers.DocumentBuilderFactory.newInstance()

        var total = 0
        var passed = 0
        var failed = 0
        var skipped = 0
        val skippedCases = mutableListOf<String>()

        val html = StringBuilder()
        html.append("<!doctype html>\n<html><head><meta charset=\"utf-8\">")
        html.append("<title>Regression Summary</title><style>")
        html.append("body { font-family: -apple-system, Segoe UI, Arial, sans-serif; margin: 24px; color: #1a1a1a; }")
        html.append("h1 { margin-bottom: 4px; } .totals { margin-bottom: 24px; }")
        html.append(".totals span { display: inline-block; margin-right: 20px; font-size: 1.1em; }")
        html.append(".passed { color: #1a7f37; } .failed { color: #cf222e; } .skipped { color: #9a6700; }")
        html.append("table { border-collapse: collapse; width: 100%; margin-bottom: 32px; }")
        html.append("th, td { border: 1px solid #d0d7de; padding: 6px 10px; text-align: left; font-size: 0.92em; vertical-align: top; }")
        html.append("th { background: #f6f8fa; } tr.FAILED, tr.ERROR { background: #fff0ef; } tr.SKIPPED { background: #fff8e6; }")
        html.append(".module-header { background: #eaeef2; font-weight: bold; font-size: 1.05em; } code { font-size: 0.85em; }")
        html.append("</style></head><body><h1>Regression Summary</h1>")
        html.append("<div id=\"totals-placeholder\"></div>")
        html.append("<table><tr><th>Module</th><th>Test Case</th><th>Status</th><th>Time (s)</th><th>Failure reason</th><th>Diagnostics</th></tr>\n")

        for (file in xmlFiles) {
            val doc = docFactory.newDocumentBuilder().parse(file)
            val suiteEl = doc.documentElement
            val className: String = suiteEl.getAttribute("name")
            val simpleClassName = className.substringAfterLast(".")
            val caseNodes = suiteEl.getElementsByTagName("testcase")

            html.append("<tr class=\"module-header\"><td colspan=\"6\">")
            html.append(simpleClassName)
            html.append(" (")
            html.append(caseNodes.length)
            html.append(" tests)</td></tr>\n")

            for (i in 0 until caseNodes.length) {
                val caseEl = caseNodes.item(i) as org.w3c.dom.Element
                val name: String = caseEl.getAttribute("name")
                val time: String = caseEl.getAttribute("time")
                val failureNodes = caseEl.getElementsByTagName("failure")
                val errorNodes = caseEl.getElementsByTagName("error")
                val skippedNodes = caseEl.getElementsByTagName("skipped")

                var status = "PASSED"
                var message = ""
                if (failureNodes.length > 0) {
                    status = "FAILED"
                    message = (failureNodes.item(0) as org.w3c.dom.Element).getAttribute("message")
                } else if (errorNodes.length > 0) {
                    status = "ERROR"
                    message = (errorNodes.item(0) as org.w3c.dom.Element).getAttribute("message")
                } else if (skippedNodes.length > 0) {
                    status = "SKIPPED"
                    // Capture the reason, not just the count. A skip is a case that did NOT
                    // run, and "chip absent" is also what a real regression looks like - so
                    // a silent skip can hide one for weeks (review finding 2).
                    message = (skippedNodes.item(0) as org.w3c.dom.Element).getAttribute("message")
                    skippedCases.add("$simpleClassName.$name - " +
                        (if (message.isBlank()) "(no reason given)" else message))
                }

                total += 1
                if (status == "PASSED") passed += 1
                if (status == "FAILED" || status == "ERROR") failed += 1
                if (status == "SKIPPED") skipped += 1

                val safeName = name.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                val safeMessage = message.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

                var diagnostics = ""
                if (status == "FAILED" || status == "ERROR") {
                    val classDir = File(diagnosticsDirFile, simpleClassName)
                    val screenshot = File(classDir, "$name.png")
                    val pageSource = File(classDir, "${name}_pagesource.xml")
                    if (screenshot.exists()) {
                        diagnostics += "<a href=\"../test-results/diagnostics/$simpleClassName/$name.png\">screenshot</a> "
                    }
                    if (pageSource.exists()) {
                        diagnostics += "<a href=\"../test-results/diagnostics/$simpleClassName/${name}_pagesource.xml\">page source</a>"
                    }
                }

                html.append("<tr class=\"")
                html.append(status)
                html.append("\"><td></td><td><code>")
                html.append(safeName)
                html.append("</code></td><td>")
                html.append(status)
                html.append("</td><td>")
                html.append(time)
                html.append("</td><td>")
                html.append(safeMessage)
                html.append("</td><td>")
                html.append(diagnostics)
                html.append("</td></tr>\n")
            }
        }

        html.append("</table></body></html>")

        val totalsHtml = "<div class=\"totals\">" +
            "<span>Total: <b>$total</b></span>" +
            "<span class=\"passed\">Passed: <b>$passed</b></span>" +
            "<span class=\"failed\">Failed: <b>$failed</b></span>" +
            "<span class=\"skipped\">Skipped: <b>$skipped</b></span></div>"
        val finalHtml = html.toString().replace("<div id=\"totals-placeholder\"></div>", totalsHtml)

        val outFile = reportFile.get().asFile
        outFile.parentFile.mkdirs()
        outFile.writeText(finalHtml)
        println("Regression summary: ${outFile.absolutePath}")
        println("Total: $total  Passed: $passed  Failed: $failed  Skipped: $skipped")
        if (skippedCases.isNotEmpty()) {
            // Printed, not just counted: a skipped case did not run, and the reason is the
            // only way to tell "precondition absent on this host" from a real regression.
            println("Skipped (${skippedCases.size}) - each with its stated reason:")
            skippedCases.forEach { println("  - $it") }
        }
    }
}

// Entity ids for the data-dependent cases (see TestData): -Dtestdata.postId=... etc. reach the
// forked test JVM, so a run can enable them without a code change.
tasks.withType<Test>().configureEach {
    System.getProperties().stringPropertyNames().filter { it.startsWith("testdata.") }
        .forEach { key -> systemProperty(key, System.getProperty(key)) }
}
