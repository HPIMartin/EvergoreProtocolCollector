package dev.schoenberg.evergore.protocolParser.acceptance.steps;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.cucumber.java.ParameterType;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;

import dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientAnswer;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientTraffic;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.KeptLogin;
import dev.schoenberg.evergore.protocolParser.acceptance.operator.LoginRequests;
import dev.schoenberg.evergore.protocolParser.acceptance.service.RunningService;
import dev.schoenberg.evergore.protocolParser.acceptance.world.Accounts;
import dev.schoenberg.evergore.protocolParser.acceptance.world.OperatorSettings;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ReverseProxy;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;
import dev.schoenberg.evergore.protocolParser.rest.filter.AcceptanceConnectionAddress;

import static dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientTraffic.LOGIN_PAGE;
import static dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientTraffic.OVERVIEWS_FIGURES;
import static dev.schoenberg.evergore.protocolParser.acceptance.operator.ClientTraffic.TOO_MANY_REQUESTS;
import static dev.schoenberg.evergore.protocolParser.acceptance.world.OperatorSettings.REVERSE_PROXY_VARIABLE;
import static org.assertj.core.api.Assertions.assertThat;

public class ReverseProxySteps {
	private static final String NO_PROXY = "the operator has named no reverse proxy";
	private static final String BLANK_PROXY = "the operator has left the reverse proxy address blank";
	private static final String THE_NEW_ADDRESS_PROXY = "192.0.2.10";
	private static final String USER_AGENT = "User-Agent";
	private static final String FORWARDED_FOR = "X-Forwarded-For";
	private static final String FORWARDED_PROTO = "X-Forwarded-Proto";
	private static final String NEXT_LINE_OF_THE_SAME_HEADER = "\r\n" + FORWARDED_FOR + ": ";
	private static final Pattern QUOTED = Pattern.compile("\"([^\"]*)\"");
	private static final Pattern LOGIN_AND_DELAY = Pattern.compile("\"([^\"]+)\" (\\d+) seconds");
	private static final int SERVED = 200;

	private final OperatorSettings settings;
	private final RunningService service;
	private final ReverseProxy proxy;
	private final ClientTraffic traffic;
	private final LoginRequests logins;
	private final Accounts accounts;
	private final ClientAnswer received;
	private final ServiceLog log;

	public ReverseProxySteps(OperatorSettings settings, RunningService service, ReverseProxy proxy, ClientTraffic traffic, LoginRequests logins, Accounts accounts,
			ClientAnswer received, ServiceLog log) {
		this.settings = settings;
		this.service = service;
		this.proxy = proxy;
		this.traffic = traffic;
		this.logins = logins;
		this.accounts = accounts;
		this.received = received;
		this.log = log;
	}

	public record ProxiedRequest(Optional<String> loginName, Duration delay) {}

	@ParameterType("the operator has named \"[^\"]+\" as the network address of the reverse proxy|the operator has named no reverse proxy|the operator has left the reverse proxy address blank")
	public String proxySetting(String phrase) {
		return phrase;
	}

	@ParameterType("for the login page without a login|with the login of \"[^\"]+\" \\d+ seconds after the first was turned away")
	public ProxiedRequest proxiedRequest(String phrase) {
		if (phrase.startsWith("for ")) {
			return new ProxiedRequest(Optional.empty(), Duration.ZERO);
		}
		Matcher parts = LOGIN_AND_DELAY.matcher(phrase);
		boolean found = parts.find();

		assertThat(found).as(phrase).isTrue();
		return new ProxiedRequest(Optional.of(parts.group(1)), Duration.ofSeconds(Long.parseLong(parts.group(2))));
	}

	@ParameterType("no network address|the (?:network address(?:es)?|entr(?:y|ies)) \"[^\"]*\"(?: on a first line and \"[^\"]*\" on a second)?")
	public List<String> named(String phrase) {
		List<String> lines = new ArrayList<>();
		Matcher quoted = QUOTED.matcher(phrase);
		while (quoted.find()) {
			lines.add(quoted.group(1));
		}
		return lines;
	}

	@ParameterType("\"[^\"]*\"|nothing")
	public Optional<String> said(String phrase) {
		return "nothing".equals(phrase) ? Optional.empty() : Optional.of(phrase.substring(1, phrase.length() - 1));
	}

	@Given("{proxySetting}")
	public void theOperatorHasSetTheReverseProxy(String setting) {
		apply(setting);
	}

	@Given("{proxySetting}, and the network address {string} was turned away for sending too many requests without a login")
	public void theOperatorHasSetTheReverseProxyAndAnAddressWasTurnedAway(String setting, String address) {
		apply(setting);
		aNetworkAddressWasTurnedAway(address);
	}

	@Given("the network address {string} was turned away for sending too many requests without a login")
	public void aNetworkAddressWasTurnedAway(String address) {
		traffic.useClient(address, Optional.empty());
		traffic.turnAway(Map.of());
	}

	@Given("the guild's new address is set up and the guild has not yet moved to it")
	public void theGuildsNewAddressIsSetUp() {
		apply(namedProxy(THE_NEW_ADDRESS_PROXY));
	}

	@Given("a client at the network address {string} without a login was turned away through the reverse proxy for sending too many requests")
	public void aClientWithoutALoginWasTurnedAwayThroughTheReverseProxy(String client) {
		traffic.useClient(proxy.address(), Optional.empty());
		traffic.turnAway(Map.of(FORWARDED_FOR, client));
	}

	@Given("a client at the network address {string} logged in as {string} was turned away through the reverse proxy for sending too many requests")
	public void aClientLoggedInWasTurnedAwayThroughTheReverseProxy(String client, String name) {
		traffic.startOffTheClocksGrid();
		traffic.useClient(proxy.address(), Optional.of(loginOf(name)));
		traffic.turnAwayWithTheClientsLogin(Map.of(FORWARDED_FOR, client));
	}

	@When("the reverse proxy passes on a request {proxiedRequest} with the browser {string}, naming {named}")
	public void theReverseProxyPassesOnARequest(ProxiedRequest request, String browser, List<String> named) {
		Map<String, String> headers = new HashMap<>(Map.of(USER_AGENT, browser));
		if (!named.isEmpty()) {
			headers.put(FORWARDED_FOR, String.join(NEXT_LINE_OF_THE_SAME_HEADER, named));
		}
		if (request.loginName().isEmpty()) {
			traffic.useClient(proxy.address(), Optional.empty());
			traffic.send(1, LOGIN_PAGE, headers);
			return;
		}
		traffic.useClient(proxy.address(), Optional.of(loginOf(request.loginName().get())));
		traffic.setTimeAfterTheClientWasTurnedAway(request.delay());
		traffic.send(1, OVERVIEWS_FIGURES, traffic.withTheClientsLogin(headers));
	}

	@When("a client at the network address {string} asks for the login page without a login directly at the service with the browser {string}, claiming to come from {string}")
	public void aClientAsksForTheLoginPageClaimingAnAddress(String client, String browser, String claimed) {
		asksForTheLoginPageClaiming(client, browser, claimed);
	}

	@When("the reverse proxy at the network address {string} passes on a request for the login page without a login with the browser {string}, claiming to come from {string}")
	public void theReverseProxyPassesOnARequestClaimingAnAddress(String sender, String browser, String claimed) {
		asksForTheLoginPageClaiming(sender, browser, claimed);
	}

	@When("a client at the network address {string} logs in as {string} with the password {string} directly at the service, claiming to have come over HTTPS")
	public void aClientLogsInClaimingHttps(String client, String name, String password) {
		logInClaimingHttps(client, name, password);
	}

	@When("the reverse proxy at the network address {string} passes on a login as {string} with the password {string}, claiming to have come over HTTPS")
	public void theReverseProxyPassesOnALoginClaimingHttps(String sender, String name, String password) {
		logInClaimingHttps(sender, name, password);
	}

	@When("the reverse proxy passes on a login as {string} with the password {string}, saying {said} about HTTPS")
	public void theReverseProxyPassesOnALoginSayingAboutHttps(String name, String password, Optional<String> said) {
		Map<String, String> headers = new HashMap<>(Map.of(AcceptanceConnectionAddress.HEADER, proxy.address()));
		said.ifPresent(entries -> headers.put(FORWARDED_PROTO, entries));
		received.remember(logins.logInSending(headers, name, password));
	}

	@Then("the operator finds the login {mark}")
	public void theOperatorFindsTheLogin(Boolean marked) {
		KeptLogin kept = KeptLogin.in(received.current());

		assertThat(kept.isMarkedForHttpsOnly()).isEqualTo(marked);
	}

	@Then("the operator finds the request's line in the service's log naming {string} and {string}")
	public void theOperatorFindsTheRequestsLine(String counted, String browser) {
		assertTheRequestsLine(counted, browser, Optional.empty());
	}

	@Then("the operator finds the request's line in the service's log naming {string} and {string}, not {string}")
	public void theOperatorFindsTheRequestsLineNotNamingAnAddress(String counted, String browser, String notCounted) {
		assertTheRequestsLine(counted, browser, Optional.of(notCounted));
	}

	@Then("the operator finds the client turned away for sending too many requests, and the request's line in the service's log naming {string} and {string}, not {string}")
	public void theOperatorFindsTheClientTurnedAwayAndTheRequestsLine(String counted, String browser, String notCounted) {
		assertThat(received.current().status()).isEqualTo(TOO_MANY_REQUESTS);
		assertTheRequestsLine(counted, browser, Optional.of(notCounted));
	}

	private void apply(String setting) {
		switch (setting) {
			case NO_PROXY -> settings.unset(REVERSE_PROXY_VARIABLE);
			case BLANK_PROXY -> settings.blank(REVERSE_PROXY_VARIABLE);
			default -> {
				String address = QUOTED.matcher(setting).results().findFirst().orElseThrow().group(1);
				proxy.named(address);
				settings.setVariable(REVERSE_PROXY_VARIABLE, address);
			}
		}
		service.restartAsDeployed().ifPresent(refused -> {
			throw refused;
		});
	}

	private static String namedProxy(String address) {
		return "the operator has named \"" + address + "\" as the network address of the reverse proxy";
	}

	private void asksForTheLoginPageClaiming(String sender, String browser, String claimed) {
		traffic.useClient(sender, Optional.empty());
		traffic.send(1, LOGIN_PAGE, Map.of(USER_AGENT, browser, FORWARDED_FOR, claimed));
	}

	private void logInClaimingHttps(String sender, String name, String password) {
		received.remember(logins.logInSending(Map.of(AcceptanceConnectionAddress.HEADER, sender, FORWARDED_PROTO, "https"), name, password));
		assertThat(received.current().status()).as("the login: " + received.current().body()).isEqualTo(SERVED);
	}

	private void assertTheRequestsLine(String counted, String browser, Optional<String> notCounted) {
		List<String> ofTheBrowser = log.lines().stream().filter(line -> line.contains(browser)).toList();

		assertThat(ofTheBrowser).as("the lines of the service's log naming " + browser).anyMatch(line -> line.contains(counted));
		notCounted.ifPresent(address -> assertThat(ofTheBrowser).as("the lines of the service's log naming " + browser).noneMatch(line -> line.contains(address)));
	}

	private String loginOf(String name) {
		return LoginRequests.loginValueIn(logins.logIn(name, accounts.chosenBy(name)));
	}
}
