package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.Duration;
import java.time.Instant;

import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.SecondBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.service.RunningService;
import dev.schoenberg.evergore.protocolParser.acceptance.world.Accounts;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioTime;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;
import dev.schoenberg.evergore.protocolParser.acceptance.world.UsageActors;

import static dev.schoenberg.evergore.protocolParser.acceptance.steps.Pages.LOGIN_HEADING;
import static dev.schoenberg.evergore.protocolParser.acceptance.steps.Pages.OVERVIEW;
import static dev.schoenberg.evergore.protocolParser.acceptance.steps.Pages.OVERVIEW_HEADING;
import static org.assertj.core.api.Assertions.assertThat;

public class LoginSteps {
	private static final String CHOOSING_ANEW_HEADING = "Neues Passwort wählen";
	private static final String ONE_MINUTE_LESS_THAN = "one minute less than ";
	private static final String MINUTES = " minutes";
	private static final String WRONG_GUESS = "Wrong-Password-1!";
	private static final String RESTING_MESSAGE = "Dein Konto ruht, bis das Protokoll wieder einen Vorgang von dir zeigt.";
	private static final String LOGIN_PAGE = "/login";
	private static final String REQUEST_LOGGED = "Client IP: ";
	private static final String REFUSED_MESSAGE = "Name oder Passwort stimmt nicht.";
	private static final String ASKED_TO_WAIT_MESSAGE = "Zu viele Versuche. Bitte warte einen Moment.";

	private final MemberBrowser browser;
	private final SecondBrowser secondBrowser;
	private final Accounts accounts;
	private final ScenarioTime time;
	private final RunningService service;
	private final ServiceLog log;
	private final UsageActors actors;
	private Instant loggedInAt;
	private Instant firstRequest;
	private String nameEntered;

	public LoginSteps(MemberBrowser browser, SecondBrowser secondBrowser, Accounts accounts, ScenarioTime time, RunningService service, ServiceLog log, UsageActors actors) {
		this.actors = actors;
		this.service = service;
		this.log = log;
		this.time = time;
		this.browser = browser;
		this.secondBrowser = secondBrowser;
		this.accounts = accounts;
	}

	@ParameterType("\\d+ days?|one minute less than \\d+ days|\\d+ hours and \\d+ minutes")
	public Duration loginAge(String age) {
		if (age.endsWith(MINUTES)) {
			String[] words = age.split(" ");
			return Duration.ofHours(Long.parseLong(words[0])).plusMinutes(Long.parseLong(words[3]));
		}
		if (age.startsWith(ONE_MINUTE_LESS_THAN)) {
			return Duration.ofDays(Long.parseLong(age.substring(ONE_MINUTE_LESS_THAN.length()).split(" ")[0])).minusMinutes(1);
		}
		return Duration.ofDays(Long.parseLong(age.split(" ")[0]));
	}

	@When("the member opens the overview {loginAge} after logging in")
	public void theMemberOpensTheOverviewAfterLoggingIn(Duration age) {
		time.setTo(loggedInAt.plus(age));
		browser.openHref(OVERVIEW);
	}

	@Given("the member has opened the overview {loginAge} after logging in")
	public void theMemberHasOpenedTheOverviewAfterLoggingIn(Duration age) {
		theMemberOpensTheOverviewAfterLoggingIn(age);
	}

	@Given("the member has logged out on the first browser")
	public void theMemberHasLoggedOutOnTheFirstBrowser() {
		browser.loggingOut().logOut();
	}

	@Given("the member's browser has spent the {int} requests without a login it may send at once, the login page among them")
	public void theMembersBrowserHasSpentTheRequestsItMaySendAtOnce(int allowed) {
		service.runAsDeployed();
		firstRequest = time.now();
		int loggedBefore = requestsLogged();
		browser.openHref(LOGIN_PAGE);
		int sentByThePage = requestsLogged() - loggedBefore;

		assertThat(sentByThePage).as("the requests the login page itself took").isBetween(1, allowed);
		browser.requestsWithoutALogin().send(allowed - sentByThePage);
	}

	@When("the member logs in as {string} with the password {string} {delay} after the first request")
	public void theMemberLogsInAfterTheFirstRequest(String name, String password, Duration delay) {
		time.setTo(firstRequest.plus(delay));
		logIn(name, password);
	}

	@When("a/the member logs in as {string} with the password {string}")
	public void aMemberLogsInWithThePassword(String name, String password) {
		logIn(name, password);
	}

	@When("a member logs in as {string} with the password {string} at the guild's old address")
	public void aMemberLogsInWithThePasswordAtTheGuildsOldAddress(String name, String password) {
		browser.opensTheServiceOffTheLoopback();
		logIn(name, password);
	}

	@When("a/the member logs in as {string} with the password {string} the member chose")
	public void aMemberLogsInWithThePasswordTheMemberChose(String name, String password) {
		logIn(name, password);
	}

	@Given("a/the member has tried to log in as {string} with the password {string}")
	public void theMemberHasTriedToLogInWithThePassword(String name, String password) {
		logIn(name, password);

		assertThat(browser.overview().messages()).contains(REFUSED_MESSAGE);
	}

	@Given("the member's browser has spent the {int} requests without a login it may send at once, the login page among them, and the member has been asked to wait at a login as {string} with the password {string} {delay} after the first request")
	public void theMemberHasBeenAskedToWaitAtALogin(int allowed, String name, String password, Duration delay) {
		theMembersBrowserHasSpentTheRequestsItMaySendAtOnce(allowed);
		theMemberLogsInAfterTheFirstRequest(name, password, delay);

		assertThat(browser.overview().messages()).contains(ASKED_TO_WAIT_MESSAGE);
	}

	@Given("a/the member has logged in as {string} with the password {string}")
	public void aMemberHasLoggedInWithThePassword(String name, String password) {
		logIn(name, password);
	}

	@Given("{word}'s account has the role {string} and a member has logged in as {string} with the password {string}")
	public void accountHasTheRoleAndAMemberHasLoggedIn(String avatar, String role, String name, String password) {
		accounts.giveTheRoleNamed(avatar, role);
		aMemberHasLoggedInWithThePassword(name, password);
	}

	@Given("{word}'s account has the role {string} and the admin has logged in as {string} with the password {string}")
	public void accountHasTheRoleAndTheAdminHasLoggedIn(String avatar, String role, String name, String password) {
		accounts.giveTheRoleNamed(avatar, role);
		theAdminHasLoggedInWithThePassword(name, password);
	}

	@Given("the admin has logged in as {string} with the password {string}")
	public void theAdminHasLoggedInWithThePassword(String name, String password) {
		logIn(name, password);
		actors.adminLoggedIn(loggedInAt, browser);
	}

	@Given("a member has logged in as {string} with the password {string} on two browsers")
	public void aMemberHasLoggedInOnTwoBrowsers(String name, String password) {
		logIn(name, password);
		secondBrowser.browser().loginForm().logIn(name, password);
	}

	@ParameterType("reset|latest reset|first reset")
	public ResetOrder resetOrder(String phrase) {
		return ResetOrder.of(phrase);
	}

	@When("a/the member/admin logs in as {string} with the password the {resetOrder} issued")
	public void aMemberLogsInWithThePasswordTheResetIssued(String name, ResetOrder order) {
		logIn(name, order.issuedTo(accounts, name));
	}

	@When("a/the member logs in as {string} with the password the reset issued to {word}")
	public void aMemberLogsInWithThePasswordTheResetIssuedTo(String name, String avatar) {
		logIn(name, accounts.issuedTo(avatar));
	}

	@Given("a member has logged in as {string} after choosing {string} in place of the password the reset issued")
	public void aMemberHasLoggedInAfterChoosing(String name, String password) {
		accounts.choosePasswordInPlaceOfTheIssuedOne(name, password);
		logIn(name, password);
	}

	@Given("a/the member has entered the name {string} and the password the reset issued on the login page")
	public void aMemberHasEnteredTheNameAndTheIssuedPassword(String name) {
		logIn(name, accounts.issuedTo(name));

		assertThat(browser.ledger().heading()).isEqualTo(CHOOSING_ANEW_HEADING);
	}

	@Given("a member has entered the name {string} and the password the reset issued on the login page and chosen {string} as the new password")
	public void aMemberHasChosenTheNewPassword(String name, String newPassword) {
		aMemberHasEnteredTheNameAndTheIssuedPassword(name);
		theMemberChoosesTheNewPassword(newPassword);

		assertThat(browser.ledger().heading()).isEqualTo(OVERVIEW_HEADING);
	}

	@Given("a member has entered the name {string} and the password the reset issued on the login page, the admin has reset the password of {string} again, which ends the password the member entered, and the member has tried to choose {string} as the new password")
	public void aMemberHasTriedToChooseAfterASecondReset(String name, String resetName, String newPassword) {
		aMemberHasEnteredTheNameAndTheIssuedPassword(name);
		accounts.reset(resetName);
		theMemberChoosesTheNewPassword(newPassword);

		assertThat(browser.ledger().heading()).isEqualTo(LOGIN_HEADING);
		assertThat(browser.overview().messages()).contains(REFUSED_MESSAGE);
	}

	@Given("a member has tried to log in as {string} with a wrong password")
	public void aMemberHasTriedToLogInWithAWrongPassword(String name) {
		logIn(name, WRONG_GUESS);
	}

	@Given("a/the member has entered the name {string} and the password the reset issued on the login page and been told the account rests")
	public void aMemberHasEnteredTheNameAndTheIssuedPasswordAndBeenToldTheAccountRests(String name) {
		logIn(name, accounts.issuedTo(name));

		assertThat(browser.overview().messages()).contains(RESTING_MESSAGE);
	}

	@When("the member chooses {string} as the new password")
	public void theMemberChoosesTheNewPassword(String newPassword) {
		browser.loginForm().chooseTheNewPassword(newPassword, newPassword);
	}

	@When("the member chooses {string} as the new password but repeats it as {string}")
	public void theMemberChoosesTheNewPasswordButRepeatsItAs(String newPassword, String repeated) {
		browser.loginForm().chooseTheNewPassword(newPassword, repeated);
	}

	@When("the member chooses the issued password as the new password")
	public void theMemberChoosesTheIssuedPasswordAsTheNewPassword() {
		String issued = accounts.issuedTo(nameEntered);
		browser.loginForm().chooseTheNewPassword(issued, issued);
	}

	private int requestsLogged() {
		return (int) log.lines().stream().filter(line -> line.startsWith(REQUEST_LOGGED)).count();
	}

	private void logIn(String name, String password) {
		nameEntered = name;
		loggedInAt = time.now();
		browser.loginForm().logIn(name, password);
		actors.memberLoggedIn(name, loggedInAt, browser);
	}
}
