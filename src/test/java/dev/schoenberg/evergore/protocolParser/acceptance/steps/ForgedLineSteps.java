package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.util.List;

import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.browser.LedgerName;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.Asking;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientAnswer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.LoginRequests;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ClientLogin;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;

import static org.assertj.core.api.Assertions.assertThat;

public class ForgedLineSteps {
	private static final String API = "/api/v1";
	private static final String LINE_BREAK = "\n";

	private final LoginRequests logins;
	private final ClientLogin clientLogin;
	private final ClientAnswer received;
	private final ServiceLog log;

	public ForgedLineSteps(LoginRequests logins, ClientLogin clientLogin, ClientAnswer received, ServiceLog log) {
		this.logins = logins;
		this.clientLogin = clientLogin;
		this.received = received;
		this.log = log;
	}

	@When("the client asks for the {ledger} ledger of {string} followed by a line break and {string} with its login")
	public void theClientAsksForTheLedgerOfANameWithALineBreakInIt(LedgerName ledger, String avatar, String text) {
		theClientAsksForTheLedgerOf(ledger, avatar + LINE_BREAK + text);
	}

	@When("the client asks for the {ledger} ledger of {string} with its login")
	public void theClientAsksForTheLedgerOfAPlainName(LedgerName ledger, String avatar) {
		theClientAsksForTheLedgerOf(ledger, avatar);
	}

	private void theClientAsksForTheLedgerOf(LedgerName ledger, String avatar) {
		received.remember(logins.asking(Asking.get(API + ledger.pathOf(avatar)), clientLogin.value()));
	}

	@Then("the operator finds no line in the service's log that begins with {string}")
	public void theOperatorFindsNoLineThatBeginsWith(String start) {
		assertThat(log.lines()).noneMatch(logged -> logged.startsWith(start));
	}

	@Then("the operator finds {string} in exactly one line of the service's log, and that line names {string}")
	public void theOperatorFindsTheTextInExactlyOneLineThatNames(String text, String name) {
		List<String> holding = log.lines().stream().filter(logged -> logged.contains(text)).toList();

		assertThat(holding).hasSize(1);
		assertThat(holding.getFirst()).contains(name);
	}
}
