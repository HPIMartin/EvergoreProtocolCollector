package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.net.URI;
import java.time.Duration;

import io.cucumber.java.en.Given;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.ReportsSeen;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.RosterName;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.SecondBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.ThirdBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioTime;
import dev.schoenberg.evergore.protocolParser.acceptance.world.UsageActors;

import static dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName.BANK;
import static dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName.STORAGE;
import static dev.schoenberg.evergore.protocolParser.acceptance.steps.Pages.OVERVIEW_HEADING;
import static dev.schoenberg.evergore.protocolParser.acceptance.steps.Pages.UNKNOWN;
import static org.assertj.core.api.Assertions.assertThat;

public class MemberUsageSteps {
	private static final String SECOND_PAGE = "?page=1";

	private final MemberBrowser browser;
	private final SecondBrowser secondBrowser;
	private final ThirdBrowser thirdBrowser;
	private final UsageActors actors;
	private final ScenarioTime time;

	public MemberUsageSteps(MemberBrowser browser, SecondBrowser secondBrowser, ThirdBrowser thirdBrowser, UsageActors actors, ScenarioTime time) {
		this.browser = browser;
		this.secondBrowser = secondBrowser;
		this.thirdBrowser = thirdBrowser;
		this.actors = actors;
		this.time = time;
	}

	@Given("the member/admin has stayed on the overview after logging in")
	public void theMemberHasStayedOnTheOverviewAfterLoggingIn() {
		String heading = browser.ledger().heading();

		assertThat(heading).isEqualTo(OVERVIEW_HEADING);
	}

	@Given("the member has stayed on the overview after logging in and followed {string}")
	public void theMemberHasStayedOnTheOverviewAfterLoggingInAndFollowed(String link) {
		theMemberHasStayedOnTheOverviewAfterLoggingIn();
		browser.followInTheFrame(link);
	}

	@Given("the member has opened a link to a page the dashboard does not have")
	public void theMemberHasOpenedALinkToAPageTheDashboardDoesNotHave() {
		browser.openHref(UNKNOWN);
	}

	@Given("the member has opened a bookmark of page zwei of the bank ledger of {string}")
	public void theMemberHasOpenedABookmarkOfPageZweiOfTheBankLedgerOf(String avatar) {
		browser.openHref(BANK.pathOf(avatar) + SECOND_PAGE);
	}

	@Given("the member has followed the name of {string} in the overview and {string}")
	public void theMemberHasFollowedTheNameInTheOverviewAnd(String name, String link) {
		browser.follow(name);
		browser.follow(link);
	}

	@Given("the member has followed {string} {int} day(s) after logging in")
	public void theMemberHasFollowedAfterLoggingIn(String link, int days) {
		timeIsThe(days);
		browser.follow(link);
	}

	@Given("the member has switched the last column to {string}")
	public void theMemberHasSwitchedTheLastColumnTo(String figure) {
		switchTheLastColumnTo(figure);
	}

	@Given("the member has switched the last column to {string}, back to {string} and to {string}")
	public void theMemberHasSwitchedTheLastColumnToBackToAndTo(String first, String second, String third) {
		switchTheLastColumnTo(first);
		switchTheLastColumnTo(second);
		switchTheLastColumnTo(third);
	}

	@Given("the member has switched the last column to {string} {int} day(s) after logging in")
	public void theMemberHasSwitchedTheLastColumnToAfterLoggingIn(String figure, int days) {
		timeIsThe(days);
		switchTheLastColumnTo(figure);
	}

	@Given("the member has sorted the active table by {string} in ascending and then in descending order")
	public void theMemberHasSortedTheActiveTableByInAscendingAndThenInDescendingOrder(String header) {
		reportingOnce(() -> browser.clickTheColumnHeader(RosterName.ACTIVE, header));
		reportingOnce(() -> browser.clickTheColumnHeader(RosterName.ACTIVE, header));
	}

	@Given("the other member has opened {bookmark}")
	public void theOtherMemberHasOpened(String path) {
		secondBrowser.browser().openHref(path);
	}

	@Given("the other member has reloaded the storage ledger of {string}")
	public void theOtherMemberHasReloadedTheStorageLedgerOf(String avatar) {
		MemberBrowser other = secondBrowser.browser();

		String shownPath = URI.create(other.lastReachedUrl()).getRawPath();

		assertThat(shownPath).isEqualTo(STORAGE.pathOf(avatar));
		other.reload();
	}

	@Given("a third member has logged in as {string} with the password {string}")
	public void aThirdMemberHasLoggedIn(String name, String password) {
		thirdBrowser.browser().loginForm().logIn(name, password);
		actors.memberLoggedIn(name, time.now(), thirdBrowser.browser());
	}

	@Given("the third member has opened {bookmark}")
	public void theThirdMemberHasOpened(String path) {
		thirdBrowser.browser().openHref(path);
	}

	private void switchTheLastColumnTo(String figure) {
		reportingOnce(() -> browser.choose(figure));
	}

	private void reportingOnce(Runnable action) {
		ReportsSeen before = browser.reportsSeen();
		action.run();
		browser.awaitAReportSince(before);
	}

	private void timeIsThe(int days) {
		time.setTo(actors.loggedInAt(actors.lastMember()).plus(Duration.ofDays(days)));
	}
}
