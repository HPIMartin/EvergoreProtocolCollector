package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.schoenberg.evergore.protocolParser.rest.filter.AcceptanceConnectionAddress;

import static java.nio.charset.StandardCharsets.UTF_8;

public class LoginRequests {
	public static final String SESSION_COOKIE = "epc_session";

	private static final String LOGIN = "/api/v1/login";
	private static final String NEW_PASSWORD = "/api/v1/login/new-password";
	private static final String LOGOUT = "/api/v1/logout";
	private static final String PASSWORD = "/api/v1/password";
	private static final String USAGE_EVENTS = "/api/v1/usage/events";
	private static final String ACCOUNTS = "/api/v1/admin/accounts";
	private static final String SET_COOKIE = "Set-Cookie";
	private static final String ADDRESS_PREFIX = "10.1.";
	private static final int ADDRESSES_PER_BLOCK = 250;
	private static final ObjectMapper JSON = new ObjectMapper();

	private final ServiceRequests requests;
	private int addressesUsed;

	public LoginRequests(ServiceRequests requests) {
		this.requests = requests;
	}

	public Answer logIn(String name, String password) {
		return requests.post(LOGIN, json(Map.of("name", name, "password", password)), fromAFreshAddress());
	}

	public Answer logIn(String name, String password, String next) {
		return requests.post(LOGIN, json(Map.of("name", name, "password", password, "next", next)), fromAFreshAddress());
	}

	public static String nextIn(Answer answer) {
		try {
			return JSON.readTree(answer.body()).path("next").asText();
		} catch (JsonProcessingException e) {
			throw new AssertionError("The login's answer is not JSON: " + answer.body(), e);
		}
	}

	public Answer chooseNewPassword(String name, String issuedPassword, String newPassword) {
		return requests.post(NEW_PASSWORD, json(Map.of("name", name, "issuedPassword", issuedPassword, "newPassword", newPassword)), fromAFreshAddress());
	}

	public Answer logInSending(Map<String, String> headers, String name, String password) {
		return requests.post(LOGIN, json(Map.of("name", name, "password", password)), headers);
	}

	public Answer chooseNewPasswordSending(Map<String, String> headers, String name, String issuedPassword, String newPassword) {
		return requests.post(NEW_PASSWORD, json(Map.of("name", name, "issuedPassword", issuedPassword, "newPassword", newPassword)), headers);
	}

	public Answer changePasswordSending(Map<String, String> headers, String loginValue, String currentPassword, String newPassword) {
		return requests.post(PASSWORD, json(Map.of("currentPassword", currentPassword, "newPassword", newPassword)), withTheLogin(headers, loginValue));
	}

	public Answer logOutSending(Map<String, String> headers, String loginValue) {
		return requests.post(LOGOUT, "", withTheLogin(headers, loginValue));
	}

	public Answer logInFrom(String client, String name, String password) {
		return requests.post(LOGIN, json(Map.of("name", name, "password", password)), Map.of(AcceptanceConnectionAddress.HEADER, client));
	}

	public Answer asking(String address, String loginValue) {
		return requests.get(address, withTheLogin(fromAFreshAddress(), loginValue));
	}

	public Answer asking(Asking asking, String loginValue) {
		return requests.ask(asking, withTheLogin(fromAFreshAddress(), loginValue));
	}

	public Answer report(String loginValue, String body) {
		return requests.post(USAGE_EVENTS, body, withTheLogin(fromAFreshAddress(), loginValue));
	}

	public Answer listAccounts(String loginValue) {
		return asking(Asking.get(ACCOUNTS), loginValue);
	}

	public Answer resetPassword(String loginValue, String name) {
		return asking(Asking.post(resetAddressOf(name)), loginValue);
	}

	public static String resetAddressOf(String name) {
		return ACCOUNTS + "/" + URLEncoder.encode(name, UTF_8).replace("+", "%20") + "/reset";
	}

	public static Asking roleAsking(String role, String name) {
		return Asking.post(ACCOUNTS + "/" + URLEncoder.encode(name, UTF_8).replace("+", "%20") + "/role", json(Map.of("role", role)));
	}

	public static String roleIn(Answer accounts, String name) {
		try {
			for (JsonNode account : JSON.readTree(accounts.body())) {
				if (name.equals(account.path("name").asText())) {
					return account.path("role").asText();
				}
			}
			throw new AssertionError("The list of accounts names no " + name + ": " + accounts.body());
		} catch (JsonProcessingException e) {
			throw new AssertionError("The list of accounts is not JSON: " + accounts.body(), e);
		}
	}

	public static List<String> nameAndRoleIn(Answer who) {
		try {
			JsonNode login = JSON.readTree(who.body());
			return List.of(login.path("name").asText(), login.path("role").asText());
		} catch (JsonProcessingException e) {
			throw new AssertionError("The answer to who is logged in is not JSON: " + who.body(), e);
		}
	}

	public static List<String> namesIn(Answer accounts) {
		try {
			List<String> names = new ArrayList<>();
			JSON.readTree(accounts.body()).forEach(account -> names.add(account.path("name").asText()));
			return names;
		} catch (JsonProcessingException e) {
			throw new AssertionError("The list of accounts is not JSON: " + accounts.body(), e);
		}
	}

	public static String passwordIn(Answer reset) {
		try {
			return JSON.readTree(reset.body()).path("password").asText();
		} catch (JsonProcessingException e) {
			throw new AssertionError("The reset's answer is not JSON: " + reset.body(), e);
		}
	}

	public Answer changePassword(String loginValue, Optional<String> currentPassword, String newPassword) {
		Map<String, String> fields = new HashMap<>(Map.of("newPassword", newPassword));
		currentPassword.ifPresent(current -> fields.put("currentPassword", current));
		Map<String, String> headers = new HashMap<>(fromAFreshAddress());
		headers.put("Cookie", SESSION_COOKIE + "=" + loginValue);
		return requests.post(PASSWORD, json(fields), headers);
	}

	public Answer logOut(String loginValue) {
		Map<String, String> headers = new HashMap<>(fromAFreshAddress());
		headers.put("Cookie", SESSION_COOKIE + "=" + loginValue);
		return requests.post(LOGOUT, "", headers);
	}

	public static String loginValueIn(Answer answer) {
		String cookie = answer.header(SET_COOKIE).orElseThrow(() -> new AssertionError("The service set no cookie, it answered " + answer.status() + ": " + answer.body()));
		String pair = cookie.split(";", 2)[0];
		if (!pair.startsWith(SESSION_COOKIE + "=")) {
			throw new AssertionError("The service set another cookie than the login: " + cookie);
		}
		return pair.substring(SESSION_COOKIE.length() + 1);
	}

	public static Map<String, String> withTheLogin(Map<String, String> headers, String loginValue) {
		Map<String, String> withTheCookie = new HashMap<>(headers);
		withTheCookie.put("Cookie", SESSION_COOKIE + "=" + loginValue);
		return withTheCookie;
	}

	private Map<String, String> fromAFreshAddress() {
		int used = addressesUsed++;
		return Map.of(AcceptanceConnectionAddress.HEADER, ADDRESS_PREFIX + used / ADDRESSES_PER_BLOCK + "." + (used % ADDRESSES_PER_BLOCK + 1));
	}

	private static String json(Map<String, String> fields) {
		try {
			return JSON.writeValueAsString(fields);
		} catch (JsonProcessingException e) {
			throw new IllegalStateException(e);
		}
	}
}
