package io.github.khaledx5.incidentassistant.incident.web;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.ColorScheme;
import com.microsoft.playwright.options.ReducedMotion;
import io.github.khaledx5.incidentassistant.FakeChatConfiguration;
import io.github.khaledx5.incidentassistant.FakeEmbeddingConfiguration;
import io.github.khaledx5.incidentassistant.PostgresTestConfiguration;
import io.github.khaledx5.incidentassistant.incident.application.IncidentStore;
import io.github.khaledx5.incidentassistant.incident.domain.Alert;
import io.github.khaledx5.incidentassistant.incident.domain.Conclusion;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Citation;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Reference;
import io.github.khaledx5.incidentassistant.incident.domain.Diagnosis.Statement;
import io.github.khaledx5.incidentassistant.incident.domain.Incident;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Opens the page in the Chrome that is installed on this machine, against the real API and database. */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
            "spring.ai.model.embedding=none",
            "spring.ai.model.chat=none",
            "spring.kafka.listener.auto-startup=false",
            "spring.kafka.admin.auto-create=false"
        })
@Import({PostgresTestConfiguration.class, FakeEmbeddingConfiguration.class, FakeChatConfiguration.class})
class IncidentPageIT {

    private static final Citation DIAGNOSIS = new Citation("gc", "Long garbage collection pauses", "Diagnosis");
    private static final Citation MITIGATION = new Citation("gc", "Long garbage collection pauses", "Mitigation");
    private static final List<Citation> CONFLICTS = List.of(
            new Citation("gc-a", "Change by Ann", "Mitigation"), new Citation("gc-b", "Change by Bob", "Mitigation"));
    private static final Diagnosis WITHOUT_SECOND = new Diagnosis(
            new Statement("A cache without a size limit fills the old generation.", List.of(DIAGNOSIS)),
            List.of(
                    new Statement("Look for `Pause Full` in the GC log.", List.of(DIAGNOSIS)),
                    new Statement("Limit the cache with `maximumSize`.", List.of(DIAGNOSIS, MITIGATION))),
            null,
            List.of());
    private static final Conclusion EXPLAINED = Conclusion.diagnosed(WITHOUT_SECOND);

    private static Playwright playwright;
    private static Browser browser;

    @LocalServerPort
    private int port;

    @Autowired
    private IncidentStore incidents;

    @Autowired
    private JdbcClient database;

    private final List<String> problems = new ArrayList<>();
    private Page page;

    @BeforeAll
    static void startBrowser() {
        playwright = Playwright.create(
                new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1")));
        browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setChannel("chrome"));
    }

    @AfterAll
    static void stopBrowser() {
        playwright.close();
    }

    @BeforeEach
    void openTab() {
        database.sql("DELETE FROM incident").update();
        // The final look at once, so that nothing is measured halfway through an animation.
        page = browser.newPage(new Browser.NewPageOptions().setReducedMotion(ReducedMotion.REDUCE));
        page.onConsoleMessage(message -> {
            if ("error".equals(message.type())) {
                problems.add(message.text());
            }
        });
        page.onPageError(problems::add);
    }

    @AfterEach
    void closeTab() {
        page.context().close();
    }

    @Test
    void connectsEveryClaimWithThePassagesItComesFrom() {
        explained("JvmGcPauseLong");

        open();

        assertThat(page.locator("h1")).hasText("JvmGcPauseLong");
        assertThat(page.locator(".claim h3")).hasText(new String[] {"Likely cause", "First", "Then"});
        assertThat(page.locator(".claim code")).hasText(new String[] {"Pause Full", "maximumSize"});
        // Two passages for four citations: a passage is shown once, however often it is used.
        assertThat(page.locator(".source")).hasCount(2);
        assertThat(page.locator(".threads path")).hasCount(4);
        assertThat(page.locator(".claim").last().locator(".from li")).hasText(new String[] {
            "Long garbage collection pauses, Diagnosis", "Long garbage collection pauses, Mitigation"
        });
        assertThat(page.locator(".also")).hasCount(0);
        assertThat(page.locator(".conflict")).hasCount(0);
        assertThat(problems).isEmpty();
    }

    @Test
    void namesASecondRunbookWithoutConnectingItToAClaim() {
        explained("PodUnstable", "The container runs out of memory");

        open();

        assertThat(page.locator(".also h3")).hasText("Also check");
        assertThat(page.locator(".also strong")).hasText("The container runs out of memory");
        assertThat(page.locator(".also")).containsText("does not use it");
        assertThat(page.locator(".threads path")).hasCount(4);
        assertThat(problems).isEmpty();
    }

    @Test
    void warnsAboveTheStepsWhenChangesContradictEachOther() {
        explained("JvmGcPauseLong", "Another runbook", CONFLICTS);

        open();

        assertThat(page.locator(".conflict h2")).hasText("More than one change of the same section");
        assertThat(page.locator(".conflict li"))
                .hasText(new String[] {"Change by Ann, Mitigation", "Change by Bob, Mitigation"});
        assertThat(page.locator(".conflict").boundingBox().y)
                .isLessThan(page.locator(".claim").first().boundingBox().y);
        assertThat(problems).isEmpty();
    }

    @Test
    void keepsOnlyWhatBelongsToTheBoxUnderThePointer() {
        explained("JvmGcPauseLong");
        open();

        page.locator(".source").last().hover();

        assertThat(page.locator(".threads path[data-related]")).hasCount(1);
        assertThat(page.locator(".claim[data-related] h3")).hasText("Then");
        page.locator("h1").hover();
        assertThat(page.locator("[data-related]")).hasCount(0);
    }

    @ParameterizedTest
    @CsvSource({"NOT_ENOUGH_EVIDENCE, Not enough evidence", "ANSWER_REJECTED, Answer rejected"})
    void saysClearlyThatThereIsNoDiagnosis(String status, String title) {
        Incident incident = incidents.open(alert("NodeClockSkew"));
        incidents.conclude(
                incident.id(),
                status.equals("ANSWER_REJECTED") ? Conclusion.answerRejected() : Conclusion.notEnoughEvidence());

        open();

        assertThat(page.locator(".claim h3")).hasText(title);
        assertThat(page.locator(".gap")).isVisible();
        assertThat(page.locator(".threads")).hasCount(0);
    }

    @Test
    void showsTheAnswerAsSoonAsItIsThere() {
        Incident incident = incidents.open(alert("JvmGcPauseLong"));
        open();
        assertThat(page.locator(".claim h3")).hasText("Waiting for an explanation");

        incidents.conclude(incident.id(), EXPLAINED);

        assertThat(page.locator(".claim h3").first()).hasText("Likely cause");
    }

    @Test
    void staysOnTheOpenIncidentWhenANewOneArrives() {
        incidents.open(alert("First"));
        open();
        assertThat(page.locator("h1")).hasText("First");

        incidents.open(alert("Second"));

        assertThat(page.locator("nav a strong")).hasText(new String[] {"Second", "First"});
        assertThat(page.locator("h1")).hasText("First");
        page.locator("nav a").first().focus();
        page.keyboard().press("Enter");
        assertThat(page.locator("h1")).hasText("Second");
        assertThat(page.locator("nav a[aria-current=page] strong")).hasText("Second");
    }

    @Test
    void showsMarkupInAnAlertAsText() {
        String markup = "<img src=x onerror=document.title='run'>";
        Incident incident = incidents.open(alert(markup));
        incidents.conclude(
                incident.id(),
                Conclusion.diagnosed(new Diagnosis(
                        new Statement(markup, List.of(new Citation("x", markup, markup))),
                        List.of(),
                        new Reference("y", markup),
                        List.of(new Citation("z", markup, "Fix")))));

        open();

        assertThat(page.locator("h1")).hasText(markup);
        assertThat(page.locator(".claim p")).hasText(markup);
        assertThat(page.locator(".also strong")).hasText(markup);
        assertThat(page.locator(".conflict li")).hasText(markup + ", Fix");
        assertThat(page.locator("img")).hasCount(0);
        assertThat(problems).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-an-id", "00000000-0000-0000-0000-000000000000"})
    void explainsAnAddressWithoutAnIncident(String id) {
        incidents.open(alert("JvmGcPauseLong"));

        page.navigate(address() + "#" + id);

        assertThat(page.locator("h1")).hasText("Incident not found");
    }

    @Test
    void leadsFromAMissingRunbookToItsLatestIncident() {
        explained("JvmGcPauseLong");
        refused("DiskAlmostFull");
        refused("NodeClockSkew");
        refused("NodeClockSkew");
        open();

        page.locator("footer a").focus();
        page.keyboard().press("Enter");

        assertThat(page.locator("h1")).hasText("Missing runbooks");
        assertThat(page).hasTitle("Missing runbooks");
        assertThat(page.locator("main")).isFocused();
        assertThat(page.locator(".missing h2")).hasText(new String[] {"NodeClockSkew", "DiskAlmostFull"});
        assertThat(page.locator(".refusals")).hasText(new String[] {"2 times", "1 time"});
        assertThat(page.locator("nav a[aria-current]")).hasCount(0);
        assertThat(page.locator("footer")).isHidden();

        page.locator(".missing a").first().click();

        assertThat(page.locator("h1")).hasText("NodeClockSkew");
        assertThat(page.locator("nav a[aria-current=page]")).hasCount(1);
        assertThat(problems).isEmpty();
    }

    @Test
    void removesAMissingRunbookOnceTheAlertIsDiagnosed() {
        refused("NodeClockSkew");
        page.navigate(address() + "#missing-runbooks");
        assertThat(page.locator(".missing")).hasCount(1);

        explained("NodeClockSkew");
        page.reload();

        assertThat(page.locator("h1")).hasText("Missing runbooks");
        assertThat(page.locator(".note")).containsText("None right now");
        assertThat(page.locator(".missing")).hasCount(0);
    }

    @Test
    void explainsAnEmptyList() {
        open();

        assertThat(page.locator("h1")).hasText("No incidents yet");
    }

    @Test
    void keepsWhatItHasWhenTheServiceStopsAnswering() {
        incidents.open(alert("JvmGcPauseLong"));
        open();
        assertThat(page.locator("h1")).hasText("JvmGcPauseLong");

        page.route("**/api/**", Route::abort);

        assertThat(page.locator("#connection")).containsText("The service does not answer");
        assertThat(page.locator("h1")).hasText("JvmGcPauseLong");
    }

    @ParameterizedTest
    @ValueSource(ints = {320, 375, 768, 1024, 1440, 2560})
    void fitsTheScreen(int width) {
        String name = "AVeryLongAlertNameWithoutAnySpaceThatNobodyCanBreakIntoTwoLinesNicely";
        explained(name, name, List.of(new Citation(name, name, name)));
        page.setViewportSize(width, 800);

        open();

        assertThat(page.locator(".claim")).hasCount(3);
        assertThat(page.locator(".also")).isVisible();
        assertThat(page.locator(".conflict")).isVisible();
        assertThat(page.evaluate("document.documentElement.scrollWidth")).isEqualTo(width);
        assertThat(page.locator("nav").boundingBox().y).isZero();
        // Wide screens draw the sources next to the claims, narrow ones list them below each claim.
        assertThat(page.locator(".sources").isVisible()).isEqualTo(width > 760);
    }

    @ParameterizedTest
    @ValueSource(ints = {320, 375, 768, 1024, 1440, 2560})
    void fitsTheMissingRunbooksOnTheScreen(int width) {
        refused("AVeryLongAlertNameWithoutAnySpaceThatNobodyCanBreakIntoTwoLinesNicely");
        page.setViewportSize(width, 800);

        page.navigate(address() + "#missing-runbooks");

        assertThat(page.locator(".missing")).hasCount(1);
        assertThat(page.evaluate("document.documentElement.scrollWidth")).isEqualTo(width);
    }

    @ParameterizedTest
    @EnumSource(names = {"LIGHT", "DARK"})
    void hasNoAccessibilityViolations(ColorScheme colours) {
        explained("JvmGcPauseLong", "The container runs out of memory", CONFLICTS);
        refused("NodeClockSkew");
        incidents.open(alert("RedisEvictedKeys"));
        page.emulateMedia(new Page.EmulateMediaOptions().setColorScheme(colours));
        open();

        for (String name : List.of("RedisEvictedKeys", "JvmGcPauseLong")) {
            page.locator("nav a", new Page.LocatorOptions().setHasText(name)).click();
            assertThat(page.locator("h1")).hasText(name);
            assertThat(new AxeBuilder(page).analyze().getViolations()).isEmpty();
        }
        page.locator("footer a").click();
        assertThat(page.locator(".missing")).hasCount(1);
        assertThat(new AxeBuilder(page).analyze().getViolations()).isEmpty();
    }

    @Test
    void runsOnlyItsOwnFiles() {
        List<String> requests = new ArrayList<>();
        page.onRequest(request -> requests.add(request.url()));

        Response response = open();
        page.waitForLoadState();

        assertThat(response.headerValue("content-security-policy"))
                .contains("default-src 'none'", "script-src 'self'", "frame-ancestors 'none'")
                .doesNotContain("unsafe");
        assertThat(requests).isNotEmpty().allMatch(url -> url.startsWith(address()));
        assertThat(problems).isEmpty();
    }

    private Response open() {
        return page.navigate(address());
    }

    private String address() {
        return "http://localhost:" + port + "/";
    }

    private void explained(String name) {
        incidents.conclude(incidents.open(alert(name)).id(), EXPLAINED);
    }

    private void explained(String name, String alsoCheck) {
        explained(name, alsoCheck, List.of());
    }

    private void explained(String name, String alsoCheck, List<Citation> conflicts) {
        Diagnosis diagnosis = new Diagnosis(
                WITHOUT_SECOND.cause(), WITHOUT_SECOND.nextSteps(), new Reference("another", alsoCheck), conflicts);
        incidents.conclude(incidents.open(alert(name)).id(), Conclusion.diagnosed(diagnosis));
    }

    private void refused(String name) {
        incidents.conclude(incidents.open(alert(name)).id(), Conclusion.notEnoughEvidence());
    }

    private static Alert alert(String name) {
        return new Alert(
                UUID.randomUUID().toString(),
                name,
                "catalog",
                "critical",
                "Requests stall for several seconds.",
                "Garbage collection paused the service for 4.2 s.",
                Instant.parse("2026-12-24T12:00:00Z"));
    }
}
