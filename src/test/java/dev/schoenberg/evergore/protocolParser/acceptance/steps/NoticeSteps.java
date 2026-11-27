package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.browser.SecondBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ScenarioTime;
import dev.schoenberg.evergore.protocolParser.acceptance.world.UsageActors;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ViewedBrowser;

import static org.assertj.core.api.Assertions.assertThat;

public class NoticeSteps {
	private final SecondBrowser secondBrowser;
	private final ViewedBrowser viewed;
	private final UsageActors actors;
	private final ScenarioTime time;

	public NoticeSteps(SecondBrowser secondBrowser, ViewedBrowser viewed, UsageActors actors, ScenarioTime time) {
		this.secondBrowser = secondBrowser;
		this.viewed = viewed;
		this.actors = actors;
		this.time = time;
	}

	@Then("the notice offers the button {string}")
	public void theNoticeOffersTheButton(String label) {
		assertThat(viewed.current().notice().buttons()).contains(label);
	}

	@Then("the page offers no button {string}")
	public void thePageOffersNoButton(String label) {
		assertThat(viewed.current().notice().pageButtons()).doesNotContain(label);
	}

	@When("the member follows the notice's link {string}")
	public void theMemberFollowsTheNoticesLink(String linkText) {
		membersBrowser().follow(linkText);
	}

	@When("the member answers the notice with {string}")
	public void theMemberAnswersTheNoticeWith(String buttonLabel) {
		membersBrowser().noticeAnswering().answer(buttonLabel);
	}

	@Given("the member has answered the notice with {string}")
	public void theMemberHasAnsweredTheNoticeWith(String buttonLabel) {
		theMemberAnswersTheNoticeWith(buttonLabel);
	}

	@Given("the member has logged out")
	public void theMemberHasLoggedOut() {
		membersBrowser().loggingOut().logOut();
	}

	@When("a member logs in as {string} with the password {string} on another browser")
	public void aMemberLogsInOnAnotherBrowser(String name, String password) {
		logInOnTheSecondBrowser(name, password);
	}

	@When("another member logs in as {string} with the password {string}")
	public void anotherMemberLogsIn(String name, String password) {
		logInOnTheSecondBrowser(name, password);
	}

	private void logInOnTheSecondBrowser(String name, String password) {
		MemberBrowser second = secondBrowser.browser();
		second.loginForm().logIn(name, password);
		actors.memberLoggedIn(name, time.now(), second);
		viewed.lookAt(second);
	}

	private MemberBrowser membersBrowser() {
		return actors.browserOf(actors.lastMember());
	}
}
