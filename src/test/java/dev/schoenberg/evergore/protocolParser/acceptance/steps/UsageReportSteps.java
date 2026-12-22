package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientAnswer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientTraffic;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.LoginRequests;
import dev.schoenberg.evergore.protocolParser.acceptance.world.Accounts;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ClientLogin;

import static org.assertj.core.api.Assertions.assertThat;

public class UsageReportSteps {
	private static final String EVENTS = "/api/v1/usage/events";
	private static final String A_CLIENT = "198.51.100.1";
	private static final int BAD_REQUEST = 400;
	private static final int TOO_LARGE = 413;
	private static final int PADDED_TO = 100_000;
	private static final ObjectMapper JSON = new ObjectMapper();

	private final Accounts accounts;
	private final ClientLogin clientLogin;
	private final LoginRequests logins;
	private final ClientTraffic traffic;
	private final ClientAnswer received;

	public UsageReportSteps(ClientLogin clientLogin, LoginRequests logins, ClientTraffic traffic, ClientAnswer received, Accounts accounts) {
		this.accounts = accounts;
		this.clientLogin = clientLogin;
		this.logins = logins;
		this.traffic = traffic;
		this.received = received;
	}

	@ParameterType(".+")
	public String usageReport(String phrase) {
		return switch (phrase) {
			case "the overview shown" -> json(Map.of("view", "overview"));
			case "the stock page shown" -> json(Map.of("view", "stock"));
			case "the page \"Schwellen\" shown" -> json(Map.of("view", "thresholds"));
			case "the page's \"no view\" shown" -> json(Map.of("view", "none"));
			case "the last column switched to \"Vor Abzügen\"" -> json(Map.of("option", "lastColumn", "figure", "balance"));
			case "the bank ledger of \"Aurora\" shown" -> bankLedgerOf("Aurora");
			case "the bank ledger of a name of 64 characters shown" -> bankLedgerOf("a".repeat(64));
			case "the bank ledger of a name of 65 characters shown" -> bankLedgerOf("a".repeat(65));
			case "the bank ledger of a name with a line break in it shown" -> bankLedgerOf("Aur\nora");
			case "the bank ledger of a name with an angle bracket in it shown" -> bankLedgerOf("Au<ra");
			case "a view the page never reports, such as \"Kalender\"" -> json(Map.of("view", "Kalender"));
			case "an option the page never reports, such as \"Spalten ausblenden\"" -> json(Map.of("option", "Spalten ausblenden"));
			case "the overview sorted by a column it does not have" -> json(Map.of("option", "overviewSort", "column", "Spiele", "direction", "ascending"));
			case "the last column switched to a figure the page does not offer" -> json(Map.of("option", "lastColumn", "figure", "Gesamt"));
			case "something that is no report at all" -> "this is no report";
			case "the overview shown, padded to 100000 characters" -> json(Map.of("view", "overview")) + " ".repeat(PADDED_TO - json(Map.of("view", "overview")).length());
			default -> throw new AssertionError("no report is known as: " + phrase);
		};
	}

	@When("the client reports {usageReport} with its login, skipping the page")
	public void theClientReportsWithItsLogin(String body) {
		traffic.expectTheAnswerOfAUsageReport();
		received.remember(logins.report(clientLogin.value(), body));
	}

	@When("the client reports the overview shown {int} times within its first second, skipping the page")
	public void theClientReportsTheOverviewShownTimesWithinItsFirstSecond(int count) {
		traffic.startOffTheClocksGrid();
		String name = clientLogin.name();
		traffic.useClient(A_CLIENT, Optional.of(LoginRequests.loginValueIn(logins.logIn(name, accounts.chosenBy(name)))));

		traffic.post(count, EVENTS, json(Map.of("view", "overview")), traffic.withTheClientsLogin(Map.of()));
	}

	@Then("the operator finds the request refused as unreadable")
	public void theOperatorFindsTheRequestRefusedAsUnreadable() {
		assertThat(received.current().status()).isEqualTo(BAD_REQUEST);
	}

	@Then("the operator finds the request refused as too large")
	public void theOperatorFindsTheRequestRefusedAsTooLarge() {
		assertThat(received.current().status()).isEqualTo(TOO_LARGE);
	}

	private static String bankLedgerOf(String name) {
		return json(Map.of("view", "bank", "avatar", name));
	}

	private static String json(Map<String, String> fields) {
		try {
			return JSON.writeValueAsString(fields);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException(e);
		}
	}
}
