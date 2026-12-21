package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.MemberBrowser;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.Answer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.Asking;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientAnswer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.LoginRequests;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.StockRequests;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ThresholdAnswer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ThresholdAskings;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ClientLogin;

import static org.assertj.core.api.Assertions.assertThat;

public class RestockThresholdSteps {
	private static final int SERVED = 200;
	private static final int NO_CONTENT = 204;
	private static final int BAD_REQUEST = 400;
	private static final int FORBIDDEN = 403;

	private final MemberBrowser browser;
	private final ClientAnswer received;
	private final ClientLogin clientLogin;
	private final LoginRequests logins;
	private final StockRequests requests;

	public RestockThresholdSteps(MemberBrowser browser, ClientAnswer received, ClientLogin clientLogin, LoginRequests logins, StockRequests requests) {
		this.browser = browser;
		this.received = received;
		this.clientLogin = clientLogin;
		this.logins = logins;
		this.requests = requests;
	}

	@ParameterType(ThresholdAskings.REQUEST_PHRASES)
	public Asking thresholdRequest(String phrase) {
		return ThresholdAskings.of(phrase);
	}

	@ParameterType(ThresholdAskings.ORDER_PHRASES)
	public Asking thresholdOrder(String phrase) {
		return ThresholdAskings.ofOrder(phrase);
	}

	@Given("the member has set these thresholds on the page \"Schwellen\":")
	public void theMemberHasSetTheseThresholds(DataTable thresholds) {
		String login = browser.loginValue();
		for (Map<String, String> row : thresholds.asMaps()) {
			Asking setting = ThresholdAskings
					.setting(cell(row, "Gegenstand"), Optional.of(cell(row, "Qualität")).filter(text -> !text.isEmpty()).map(Integer::valueOf),
							Optional.of(cell(row, "Variante")).filter(text -> !text.isEmpty()), Optional.of(Integer.valueOf(cell(row, "Schwelle"))));
			Answer answer = logins.asking(setting, login);

			assertThat(answer.status()).as("the threshold set for " + row + ": " + answer.body()).isEqualTo(NO_CONTENT);
		}
	}

	@Given("a client logged in as {string} with the password {string} has asked with its login to {thresholdOrder}")
	public void aClientLoggedInHasAskedWithItsLoginTo(String name, String password, Asking asking) {
		Answer login = logins.logIn(name, password);
		assertThat(login.status()).as("the login: " + login.body()).isEqualTo(SERVED);

		received.remember(logins.asking(asking, LoginRequests.loginValueIn(login)));
	}

	@When("the client {thresholdRequest} with its login, skipping the page")
	public void theClientAsksWithItsLogin(Asking asking) {
		received.remember(logins.asking(asking, clientLogin.value()));
	}

	@When("the operator asks for the guild's restock thresholds with the admin key")
	public void theOperatorAsksForTheGuildsRestockThresholdsWithTheAdminKey() {
		received.remember(requests.asTheOperator(ThresholdAskings.PATH));
	}

	@Then("the operator finds them holding exactly {string}, no quality, no variant, at {int}")
	public void theOperatorFindsThemHoldingExactly(String item, int threshold) {
		Answer answer = received.current();
		assertThat(answer.status()).as("the answer: " + answer.body()).isEqualTo(SERVED);

		List<String> held = ThresholdAnswer.of(answer).heldRows();

		assertThat(held).containsExactly(item + "|||" + threshold);
	}

	@Then("the operator finds the request refused for lacking the trader's or the admin's role")
	public void theOperatorFindsTheRequestRefusedForLackingTheTradersOrTheAdminsRole() {
		assertThat(received.current().status()).isEqualTo(FORBIDDEN);
	}

	@Then("the operator finds the request refused as no whole number from 1 to 1.000.000")
	public void theOperatorFindsTheRequestRefusedAsNoWholeNumber() {
		assertThat(received.current().status()).isEqualTo(BAD_REQUEST);
		assertThat(received.current().body()).isEqualTo("{\"refusal\":\"not-a-threshold\"}");
	}

	@Then("the operator finds the request refused for naming an item the page \"Schwellen\" does not offer")
	public void theOperatorFindsTheRequestRefusedForNamingAnItemThePageDoesNotOffer() {
		assertThat(received.current().status()).isEqualTo(BAD_REQUEST);
		assertThat(received.current().body()).isEqualTo("{\"refusal\":\"item-not-offered\"}");
	}

	private static String cell(Map<String, String> row, String column) {
		return Optional.ofNullable(row.get(column)).orElse("");
	}
}
