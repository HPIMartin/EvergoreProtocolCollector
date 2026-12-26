package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.AdminPage;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.SecondBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.Answer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.Asking;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.LoginRequests;
import dev.schoenberg.evergore.protocolParser.acceptance.service.RunningService;
import dev.schoenberg.evergore.protocolParser.acceptance.world.CollectionRuns;
import dev.schoenberg.evergore.protocolParser.acceptance.world.GameProtocols;
import dev.schoenberg.evergore.protocolParser.acceptance.world.LedgerFaults;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioTime;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ViewedBrowser;

import static org.assertj.core.api.Assertions.assertThat;

public class CollectionStartSteps {
	private static final String ADMIN_PAGE = "/admin";
	private static final String COLLECTION = "/api/v1/admin/collection";
	private static final String READ_ADMIN = "read-admin.js";
	private static final int REFUSED_AS_CONFLICTING = 409;
	private static final String LOADED_PAGE_STARTS_WITH = "Stand: ";

	private final RunningService service;
	private final GameProtocols protocols;
	private final LedgerFaults faults;
	private final ScenarioTime time;
	private final ServiceLog log;
	private final CollectionRuns runs;
	private final MemberBrowser browser;
	private final SecondBrowser secondBrowser;
	private final ViewedBrowser viewed;
	private final LoginRequests logins;

	public CollectionStartSteps(RunningService service, GameProtocols protocols, LedgerFaults faults, ScenarioTime time, ServiceLog log, CollectionRuns runs, MemberBrowser browser,
			SecondBrowser secondBrowser, ViewedBrowser viewed, LoginRequests logins) {
		this.service = service;
		this.protocols = protocols;
		this.faults = faults;
		this.time = time;
		this.log = log;
		this.runs = runs;
		this.browser = browser;
		this.secondBrowser = secondBrowser;
		this.viewed = viewed;
		this.logins = logins;
	}

	@ParameterType(".+")
	public String restOfLine(String text) {
		return text;
	}

	@When("the admin starts a collection on the admin page at {moment}")
	public void theAdminStartsACollectionOnTheAdminPage(LocalDateTime moment) {
		startOnTheAdminPage(browser, moment);
	}

	@Given("the admin started a collection on the admin page at {moment}")
	public void theAdminStartedACollectionOnTheAdminPage(LocalDateTime moment) {
		startOnTheAdminPage(browser, moment);
	}

	@Given("the admin started a collection on the admin page at {moment} and that collection has finished")
	public void theAdminStartedACollectionAndItHasFinished(LocalDateTime moment) {
		startOnTheAdminPage(browser, moment);
		thatCollectionFinishes();
	}

	@Given("the admin started a collection on the admin page at {moment} and it finished {int} minutes later")
	public void theAdminStartedACollectionAndItFinishedLater(LocalDateTime moment, int minutes) {
		startedAndFinishedAfter(moment, Duration.ofMinutes(minutes));
	}

	@Given("the admin started a collection on the admin page at {moment} and it finished {int} seconds later")
	public void theAdminStartedACollectionAndItFinishedSecondsLater(LocalDateTime moment, int seconds) {
		startedAndFinishedAfter(moment, Duration.ofSeconds(seconds));
	}

	@Given("the admin started a collection on the admin page at {moment} and it finished 1 minute later")
	public void theAdminStartedACollectionAndItFinishedAMinuteLater(LocalDateTime moment) {
		startedAndFinishedAfter(moment, Duration.ofMinutes(1));
	}

	@Given("the admin started a collection on the admin page at {moment} and it finished 1 minute and 59 seconds later")
	public void theAdminStartedACollectionAndItFinishedAMinuteAndFiftyNineSecondsLater(LocalDateTime moment) {
		startedAndFinishedAfter(moment, Duration.ofSeconds(119));
	}

	@Given("the admin started a collection on the admin page at {moment}, a start by hand was refused while it was running, and it finished {int} minutes after its start")
	public void theAdminStartedACollectionAndAStartByHandWasRefusedWhileItRan(LocalDateTime moment, int minutes) {
		startOnTheAdminPage(browser, moment);
		assertTheStartByHandIsRefusedAs("running");
		time.setTo(moment.plusMinutes(minutes));
		thatCollectionFinishes();
	}

	@Given("the daily collection ran at {moment}, and a start by hand was refused {int} minutes after it for coming within the hour")
	public void theDailyCollectionRanAndAStartByHandWasRefusedWithinTheHour(LocalDateTime moment, int minutes) {
		theDailyCollectionFallsDueAndFinishes(moment);
		time.setTo(moment.plusMinutes(minutes));
		assertTheStartByHandIsRefusedAs("too-early");
	}

	@Given("the game cannot be reached and the admin started a collection on the admin page at {moment} and it finished {int} minutes later")
	public void theGameCannotBeReachedAndTheAdminStartedACollection(LocalDateTime moment, int minutes) {
		protocols.cutOff();
		theAdminStartedACollectionAndItFinishedLater(moment, minutes);
	}

	@Given("the guild's figures cannot be saved and the admin started a collection on the admin page at {moment} and it finished {int} minutes later")
	public void theFiguresCannotBeSavedAndTheAdminStartedACollection(LocalDateTime moment, int minutes) {
		faults.refuseToSaveFigures();
		theAdminStartedACollectionAndItFinishedLater(moment, minutes);
	}

	@Given("the admin started a collection on the admin page at {moment} and it finished {int} minutes after its start, and then the daily collection fell due at {moment} and finished")
	public void theAdminStartedACollectionAndThenTheDailyOneFellDue(LocalDateTime moment, int minutes, LocalDateTime daily) {
		theAdminStartedACollectionAndItFinishedLater(moment, minutes);
		theDailyCollectionFallsDueAndFinishes(daily);
	}

	@Given("the admin started a collection on the admin page at {moment}, the daily collection fell due at {moment} while it was running and was skipped, and it finished {int} minutes after its start")
	public void theAdminStartedACollectionAndTheDailyOneWasSkipped(LocalDateTime moment, LocalDateTime daily, int minutes) {
		startOnTheAdminPage(browser, moment);
		theDailyCollectionFallsDueWhileThatCollectionRuns(daily);
		time.setTo(moment.plusMinutes(minutes));
		thatCollectionFinishes();
	}

	@Given("the admin has started a collection on the admin page at {moment} on another browser")
	public void theAdminHasStartedACollectionOnAnotherBrowser(LocalDateTime moment) {
		startOnTheAdminPage(secondBrowser.browser(), moment);
	}

	@Given("the admin started a collection on the admin page on another browser at {moment}")
	public void theAdminStartedACollectionOnAnotherBrowser(LocalDateTime moment) {
		startOnTheAdminPage(secondBrowser.browser(), moment);
	}

	@Given("that collection has finished")
	public void thatCollectionHasFinished() {
		thatCollectionFinishes();
	}

	@When("that collection finishes")
	public void thatCollectionFinishes() {
		protocols.release();
		service.awaitTheCollectionsStartedByHand();
		service.awaitTheDailyCollectionInTheBackground();
	}

	@Given("the daily collection fell due at {moment}")
	public void theDailyCollectionFellDue(LocalDateTime moment) {
		startTheDailyCollectionHeld(moment);
	}

	@When("the daily collection falls due at {moment} and the admin opens the admin page while it runs")
	public void theDailyCollectionFallsDueAndTheAdminOpensTheAdminPage(LocalDateTime moment) {
		startTheDailyCollectionHeld(moment);
		openTheAdminPage();
	}

	@When("the daily collection falls due at {moment} while that collection runs")
	public void theDailyCollectionFallsDueWhileThatCollectionRuns(LocalDateTime moment) {
		time.setTo(moment);
		assertThat(service.runTheDailyCollection()).as("the daily collections the service scheduled").isEqualTo(1);
	}

	@Given("the daily collection fell due at {moment} while that collection was running")
	public void theDailyCollectionFellDueWhileThatCollectionWasRunning(LocalDateTime moment) {
		theDailyCollectionFallsDueWhileThatCollectionRuns(moment);
	}

	@When("the daily collection falls due at {moment} and finishes")
	public void theDailyCollectionFallsDueAndFinishes(LocalDateTime moment) {
		time.setTo(moment);
		runs.dailyStarted(moment, log.lines().size());
		assertThat(service.runTheDailyCollection()).as("the daily collections the service scheduled").isEqualTo(1);
	}

	@Given("the daily collection was the last to start")
	public void theDailyCollectionWasTheLastToStart() {
		assertThat(runs.dailyStart()).isNotNull();
	}

	@Given("the daily collection was the last to start, and a start by hand was refused {int} minutes after it for coming within the hour")
	public void theDailyCollectionWasTheLastToStartAndAStartByHandWasRefused(int minutes) {
		time.setTo(runs.dailyStart().plusMinutes(minutes));
		assertTheStartByHandIsRefusedAs("too-early");
	}

	@Given("the service has been restarted {int} minutes after the start of the daily collection")
	public void theServiceHasBeenRestarted(int minutes) {
		time.setTo(runs.dailyStart().plusMinutes(minutes));
		service.restart();
	}

	@Given("the admin has opened the admin page at {moment}, which offers {string}")
	public void theAdminHasOpenedTheAdminPageAtWhichOffers(LocalDateTime moment, String button) {
		time.setTo(moment);
		openTheAdminPageOffering(button);
	}

	@Given("the admin has opened the admin page {int} minutes after the start of the daily collection, which offers {string}")
	public void theAdminHasOpenedTheAdminPageAfterTheDailyCollection(int minutes, String button) {
		time.setTo(runs.dailyStart().plusMinutes(minutes));
		openTheAdminPageOffering(button);
	}

	@Given("the admin has opened the admin page while that collection was running")
	public void theAdminHasOpenedTheAdminPageWhileThatCollectionWasRunning() {
		secondBrowser.browser().opening().openAsTheAdmin(ADMIN_PAGE);
	}

	@When("the admin starts a collection on the page opened before, while that collection runs")
	public void theAdminStartsACollectionOnThePageOpenedBefore() {
		browser.collectionStart().click();
		viewed.lookAt(browser);
	}

	@When("the admin starts a collection on the page opened before, {int} minutes after the start of that collection")
	public void theAdminStartsACollectionOnThePageOpenedBeforeAfterThatCollection(int minutes) {
		time.setTo(runs.lastStart().plusMinutes(minutes));
		theAdminStartsACollectionOnThePageOpenedBefore();
	}

	@When("the admin opens the admin page {int} minutes after starting a collection on it at {moment}, while it runs")
	public void theAdminOpensTheAdminPageAfterStartingACollectionOnIt(int minutes, LocalDateTime moment) {
		startOnTheAdminPage(browser, moment);
		time.setTo(moment.plusMinutes(minutes));
		openTheAdminPage();
	}

	@When("the admin opens the admin page {int} minutes after the start of {restOfLine}")
	public void theAdminOpensTheAdminPageAfterTheStartOf(int minutes, String collection) {
		time.setTo(runs.startNamed(collection).plusMinutes(minutes));
		openTheAdminPage();
	}

	@Then("the admin page offers {string}")
	public void theAdminPageOffers(String button) {
		assertThat(shownOn(browser).startButton()).isEqualTo(button);
	}

	@Then("the admin page offers no {string}")
	public void theAdminPageOffersNo(String button) {
		AdminPage page = shownOn(browser);

		assertLoaded(page);
		assertThat(page.startButton()).isNotEqualTo(button);
	}

	@Then("the admin page reads no {string}")
	public void theAdminPageReadsNo(String text) {
		AdminPage page = shownOn(browser);

		assertLoaded(page);
		assertThat(page.messages()).noneMatch(message -> message != null && message.contains(text));
	}

	@Then("the page opened before still reads {string}")
	public void thePageOpenedBeforeStillReads(String message) {
		assertThat(shownOn(secondBrowser.browser()).messages()).contains(message);
	}

	@Then("the page opened before still offers no {string}")
	public void thePageOpenedBeforeStillOffersNo(String button) {
		AdminPage page = shownOn(secondBrowser.browser());

		assertLoaded(page);
		assertThat(page.startButton()).isNotEqualTo(button);
	}

	@Then("the operator finds one line {string} in the service's log")
	public void theOperatorFindsOneLineInTheServicesLog(String line) {
		assertThat(log.lines()).filteredOn(line::equals).hasSize(1);
	}

	@Then("the operator finds one line {string} in the service's log since the start of that collection")
	public void theOperatorFindsOneLineSinceTheStartOfThatCollection(String line) {
		assertThat(linesSince(runs.lastStart())).filteredOn(line::equals).hasSize(1);
	}

	@Then("the operator finds no line {string} in the service's log since the start of that collection")
	public void theOperatorFindsNoLineSinceTheStartOfThatCollection(String line) {
		assertThat(linesSince(runs.lastStart())).filteredOn(line::equals).isEmpty();
	}

	@Then("the operator finds one line {string} in the service's log since the start of the collection of {moment}")
	public void theOperatorFindsOneLineSinceTheStartOfTheCollectionOf(String line, LocalDateTime start) {
		assertThat(linesSince(start)).filteredOn(line::equals).hasSize(1);
	}

	private void startedAndFinishedAfter(LocalDateTime moment, Duration duration) {
		startOnTheAdminPage(browser, moment);
		time.setTo(moment.plus(duration));
		thatCollectionFinishes();
	}

	private void assertTheStartByHandIsRefusedAs(String reason) {
		Answer answer = askForACollectionWithTheAdminKey();

		assertThat(answer.status()).as("the answer to the start by hand: " + answer.body()).isEqualTo(REFUSED_AS_CONFLICTING);
		assertThat(answer.body()).as("the refusal of the start by hand").contains("\"" + reason + "\"");
	}

	private void startOnTheAdminPage(MemberBrowser startingBrowser, LocalDateTime moment) {
		time.setTo(moment);
		protocols.holdTheNextAnswer();
		runs.startedByHand(moment, log.lines().size());
		startingBrowser.opening().openAsTheAdmin(ADMIN_PAGE);
		startingBrowser.collectionStart().click();
		protocols.awaitAsked();
		viewed.lookAt(startingBrowser);
	}

	private void startTheDailyCollectionHeld(LocalDateTime moment) {
		time.setTo(moment);
		protocols.holdTheNextAnswer();
		runs.dailyStarted(moment, log.lines().size());
		service.startTheDailyCollectionInTheBackground();
		protocols.awaitAsked();
	}

	private void openTheAdminPageOffering(String button) {
		openTheAdminPage();

		assertThat(shownOn(browser).startButton()).isEqualTo(button);
	}

	private void openTheAdminPage() {
		browser.opening().openAsTheAdmin(ADMIN_PAGE);
		viewed.lookAt(browser);
	}

	private Answer askForACollectionWithTheAdminKey() {
		Answer loggedIn = logins.logIn("admin", log.adminKeyNamed());

		return logins.asking(Asking.post(COLLECTION), LoginRequests.loginValueIn(loggedIn));
	}

	private List<String> linesSince(LocalDateTime start) {
		return log.lines().subList(runs.logSizeAtStartOf(start), log.lines().size());
	}

	private static void assertLoaded(AdminPage page) {
		assertThat(page.messages()).as("the loaded admin page").anyMatch(message -> message != null && message.startsWith(LOADED_PAGE_STARTS_WITH));
	}

	private static AdminPage shownOn(MemberBrowser on) {
		return on.read(READ_ADMIN, AdminPage.class);
	}
}
