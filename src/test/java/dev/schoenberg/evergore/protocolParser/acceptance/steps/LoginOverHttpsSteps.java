package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.Map;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.operator.Answer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ArrivalWay;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientAnswer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.KeptLogin;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.LoginRequests;
import dev.schoenberg.evergore.protocolParser.acceptance.world.Accounts;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ClientLogin;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ReverseProxy;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;

import static org.assertj.core.api.Assertions.assertThat;

public class LoginOverHttpsSteps {
	private static final int SERVED = 200;

	private final LoginRequests logins;
	private final ReverseProxy proxy;
	private final ClientAnswer received;
	private final ClientLogin clientLogin;
	private final Accounts accounts;
	private final ServiceLog log;

	public LoginOverHttpsSteps(LoginRequests logins, ReverseProxy proxy, ClientAnswer received, ClientLogin clientLogin, Accounts accounts, ServiceLog log) {
		this.logins = logins;
		this.proxy = proxy;
		this.received = received;
		this.clientLogin = clientLogin;
		this.accounts = accounts;
		this.log = log;
	}

	@Given("a client has logged in as {string} with the password {string} {way}")
	public void aClientHasLoggedInWithThePassword(String name, String password, ArrivalWay way) {
		Answer answer = logins.logInSending(headersOf(way), name, password);

		assertThat(answer.status()).as("the login: " + answer.body()).isEqualTo(SERVED);
		clientLogin.remember(name, LoginRequests.loginValueIn(answer));
	}

	@When("a client logs in as {string} with the password {string} {way}")
	public void aClientLogsInWithThePassword(String name, String password, ArrivalWay way) {
		received.remember(logins.logInSending(headersOf(way), name, password));
	}

	@When("a client logs in as {string} with the admin key the service's log names {way}")
	public void aClientLogsInWithTheAdminKey(String name, ArrivalWay way) {
		received.remember(logins.logInSending(headersOf(way), name, log.adminKeyNamed()));
	}

	@When("a client gives the name {string} and the password the reset issued and chooses {string} as the new password {way}")
	public void aClientChoosesTheNewPassword(String name, String newPassword, ArrivalWay way) {
		received.remember(logins.chooseNewPasswordSending(headersOf(way), name, accounts.issuedTo(name), newPassword));
	}

	@When("the client sets {string} as {word}'s new password with her login, giving {string}, {way}")
	public void theClientSetsTheNewPassword(String newPassword, String avatar, String current, ArrivalWay way) {
		received.remember(logins.changePasswordSending(headersOf(way), clientLogin.value(), current, newPassword));
	}

	@When("the client logs out {way}")
	public void theClientLogsOut(ArrivalWay way) {
		received.remember(logins.logOutSending(headersOf(way), clientLogin.value()));
	}

	@Then("the operator finds the login the service hands the browser {mark}")
	public void theOperatorFindsTheLoginTheServiceHandsTheBrowser(Boolean marked) {
		KeptLogin kept = KeptLogin.in(received.current());

		assertThat(kept.isMarkedForHttpsOnly()).isEqualTo(marked);
	}

	@Then("the operator finds that login kept for as long, out of reach of the page's scripts, not sent along with what another site's page sends on its own, and for the same pages of the service as a login made directly at the service")
	public void theOperatorFindsThatLoginKeptLikeALoginMadeDirectly() {
		KeptLogin kept = KeptLogin.in(received.current());

		assertThat(kept.marksApartFromHttpsOnly()).containsExactlyInAnyOrder("Max-Age=" + Login.LIFETIME.toSeconds(), "Path=/", "HttpOnly", "SameSite=Lax");
	}

	@Then("the operator finds the client's browser asked to forget a login {mark}")
	public void theOperatorFindsTheClientsBrowserAskedToForgetALogin(Boolean marked) {
		KeptLogin forgotten = KeptLogin.in(received.current());

		assertThat(forgotten.value()).isEmpty();
		assertThat(forgotten.isMarkedForHttpsOnly()).isEqualTo(marked);
	}

	@Then("the operator finds the login to forget named out of reach of the page's scripts")
	public void theOperatorFindsTheLoginToForgetOutOfReachOfTheScripts() {
		KeptLogin forgotten = KeptLogin.in(received.current());

		assertThat(forgotten.marks()).contains("HttpOnly");
	}

	@Then("the operator finds the login to forget named not sent along with what another site's page sends on its own")
	public void theOperatorFindsTheLoginToForgetNotSentAlongWithWhatAnotherSiteSends() {
		KeptLogin forgotten = KeptLogin.in(received.current());

		assertThat(forgotten.marks()).contains("SameSite=Lax");
	}

	@Then("the operator finds the login to forget named for the same pages of the service the login was kept for")
	public void theOperatorFindsTheLoginToForgetNamedForTheSamePages() {
		KeptLogin forgotten = KeptLogin.in(received.current());

		assertThat(forgotten.marks()).contains("Path=/");
	}

	@Then("the operator finds the login to forget given an end that has already passed")
	public void theOperatorFindsTheLoginToForgetGivenAnEndThatHasPassed() {
		KeptLogin forgotten = KeptLogin.in(received.current());

		assertThat(forgotten.marks()).contains("Max-Age=0");
	}

	private Map<String, String> headersOf(ArrivalWay way) {
		return way.headers(proxy.address());
	}
}
