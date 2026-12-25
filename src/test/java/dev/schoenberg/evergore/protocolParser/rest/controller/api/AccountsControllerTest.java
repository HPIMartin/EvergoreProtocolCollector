package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import jakarta.inject.Inject;

import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import kong.unirest.json.JSONArray;
import kong.unirest.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoginCookie;
import dev.schoenberg.evergore.protocolParser.application.AccountRepository;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Account;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.PasswordState;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Role;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class AccountsControllerTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/accountsController/accountsController.sqlite");
	private static final Instant LOGGED_IN = Instant.parse("2026-01-05T10:00:00Z");
	private static final String SECRET_HASH = "hash-nobody-may-read";
	private static final String NEVER_MOVED = "Niemandsland";

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = AccountsControllerTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject AccountRepository accounts;
	private @Inject BankRepository bank;

	@BeforeEach
	void setup() {
		Unirest.config().verifySsl(false);
		Unirest.config().defaultBaseUrl("http://localhost:" + server.getPort());
	}

	@Test
	void answersNameRoleOwnRestsAndLatestLoginOfEveryAccountAndNothingElse() {
		accounts.addIfAbsent(new Account("Stammgast", SECRET_HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.of(LOGGED_IN)));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/accounts").header("Cookie", LoginCookie.headerFor(server)).asString();

		JSONObject listed = accountNamed(new JSONArray(response.getBody()), "Stammgast");
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(listed.keySet()).containsExactlyInAnyOrder("name", "role", "own", "rests", "lastLogin");
		assertThat(listed.getString("lastLogin")).isEqualTo("2026-01-05T10:00:00Z");
		assertThat(response.getBody()).doesNotContain(SECRET_HASH);
	}

	@Test
	void answersTheRoleOfEachAccountInItsWireName() {
		accounts.addIfAbsent(new Account("Verwalter", SECRET_HASH, PasswordState.CHOSEN, Role.ADMIN, Optional.empty()));
		accounts.addIfAbsent(new Account("Gewoehnlich", SECRET_HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));
		accounts.addIfAbsent(new Account("Haendlerin", SECRET_HASH, PasswordState.CHOSEN, Role.TRADER, Optional.empty()));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/accounts").header("Cookie", LoginCookie.headerFor(server)).asString();

		JSONArray listed = new JSONArray(response.getBody());
		String adminRole = accountNamed(listed, "Verwalter").getString("role");
		String memberRole = accountNamed(listed, "Gewoehnlich").getString("role");
		String traderRole = accountNamed(listed, "Haendlerin").getString("role");
		assertThat(List.of(adminRole, memberRole, traderRole)).containsExactly("admin", "member", "trader");
	}

	@Test
	void marksTheAccountOfTheAskingLoginAsOwn() {
		accounts.addIfAbsent(new Account("Fragender", SECRET_HASH, PasswordState.CHOSEN, Role.ADMIN, Optional.empty()));
		accounts.addIfAbsent(new Account("Andere", SECRET_HASH, PasswordState.CHOSEN, Role.ADMIN, Optional.empty()));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/accounts").header("Cookie", LoginCookie.adminHeaderFor(server, "Fragender")).asString();

		JSONArray listed = new JSONArray(response.getBody());
		boolean askersOwn = accountNamed(listed, "Fragender").getBoolean("own");
		boolean anothersOwn = accountNamed(listed, "Andere").getBoolean("own");
		assertThat(List.of(askersOwn, anothersOwn)).containsExactly(true, false);
	}

	@Test
	void answersAnAccountThatNeverLoggedInWithoutALatestLogin() {
		accounts.addIfAbsent(new Account("Neuling", SECRET_HASH, PasswordState.ISSUED, Role.MEMBER, Optional.empty()));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/accounts").header("Cookie", LoginCookie.headerFor(server)).asString();

		JSONObject listed = accountNamed(new JSONArray(response.getBody()), "Neuling");
		assertThat(listed.isNull("lastLogin")).isTrue();
	}

	@Test
	void marksTheAccountOfAnAvatarThatMovedNothingAsRestingAndTheAccountOfTheLatestMoverAsNot() {
		String latestMover = latestBankMover();
		accounts.addIfAbsent(new Account(latestMover, SECRET_HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));
		accounts.addIfAbsent(new Account(NEVER_MOVED, SECRET_HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/accounts").header("Cookie", LoginCookie.headerFor(server)).asString();

		JSONArray listed = new JSONArray(response.getBody());
		assertThat(accountNamed(listed, latestMover).getBoolean("rests")).isFalse();
		assertThat(accountNamed(listed, NEVER_MOVED).getBoolean("rests")).isTrue();
	}

	@Test
	void answersAResetWithTheNewPasswordAloneAndForbidsStoringIt() {
		accounts.addIfAbsent(new Account("Vergesslich", SECRET_HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));

		HttpResponse<String> response = Unirest.post("/api/v1/admin/accounts/Vergesslich/reset").header("Cookie", LoginCookie.headerFor(server)).asString();

		JSONObject answered = new JSONObject(response.getBody());
		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(response.getHeaders().getFirst("Cache-Control")).isEqualTo("no-store");
		assertThat(answered.keySet()).containsExactly("password");
		assertThat(answered.getString("password")).isNotBlank();
		assertThat(response.getBody()).doesNotContain(SECRET_HASH);
	}

	@Test
	void answersAResetOfANameWithoutAnAccountAsNotFound() {
		HttpResponse<String> response = Unirest.post("/api/v1/admin/accounts/Niemand/reset").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(404);
		assertThat(response.getBody()).doesNotContain("password");
	}

	@Test
	void setsTheRoleNamedInTheBodyAndAnswersNoContent() {
		accounts.addIfAbsent(new Account("Befoerderter", SECRET_HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));

		HttpResponse<String> response = postRole("Befoerderter", "{\"role\":\"admin\"}", LoginCookie.headerFor(server));

		Optional<Role> role = accounts.findByNameKey("befoerderter").map(Account::role);
		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(role).contains(Role.ADMIN);
	}

	@Test
	void setsTheTraderRoleNamedInTheBodyAndAnswersNoContent() {
		accounts.addIfAbsent(new Account("Zugewiesener", SECRET_HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));

		HttpResponse<String> response = postRole("Zugewiesener", "{\"role\":\"trader\"}", LoginCookie.headerFor(server));

		Optional<Role> role = accounts.findByNameKey("zugewiesener").map(Account::role);
		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(role).contains(Role.TRADER);
	}

	@ParameterizedTest
	@ValueSource(strings = {"{\"role\":\"superuser\"}", "{\"role\":\"Admin\"}", "{\"role\":\"Trader\"}", "{\"role\":\"\"}", "{}", ""})
	void refusesARoleOtherThanMemberTraderOrAdmin(String body) {
		accounts.addIfAbsent(new Account("Standhaft", SECRET_HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));

		HttpResponse<String> response = postRole("Standhaft", body, LoginCookie.headerFor(server));

		Optional<Role> role = accounts.findByNameKey("standhaft").map(Account::role);
		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEqualTo("{\"refusal\":\"unknown-role\"}");
		assertThat(role).contains(Role.MEMBER);
	}

	@Test
	void refusesARoleSentAsAList() {
		accounts.addIfAbsent(new Account("Standhaft", SECRET_HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));

		HttpResponse<String> response = postRole("Standhaft", "{\"role\":[\"admin\"]}", LoginCookie.headerFor(server));

		Optional<Role> role = accounts.findByNameKey("standhaft").map(Account::role);
		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEqualTo("{\"refusal\":\"unknown-role\"}");
		assertThat(role).contains(Role.MEMBER);
	}

	@Test
	void answersNotFoundForAChangeOfRoleOfANameWithoutAnAccount() {
		HttpResponse<String> response = postRole("Niemand", "{\"role\":\"admin\"}", LoginCookie.headerFor(server));

		Optional<Account> created = accounts.findByNameKey("niemand");
		assertThat(response.getStatus()).isEqualTo(404);
		assertThat(created).isEmpty();
	}

	@Test
	void refusesTakingTheOwnAdminRoleWithItsReason() {
		accounts.addIfAbsent(new Account("Selbst", SECRET_HASH, PasswordState.CHOSEN, Role.ADMIN, Optional.empty()));

		HttpResponse<String> response = postRole("Selbst", "{\"role\":\"member\"}", LoginCookie.adminHeaderFor(server, "Selbst"));

		Optional<Role> role = accounts.findByNameKey("selbst").map(Account::role);
		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getBody()).isEqualTo("{\"refusal\":\"own-admin-role\"}");
		assertThat(role).contains(Role.ADMIN);
	}

	@Test
	void refusesChangingTheOwnAdminAccountToTheTraderRoleWithTheReasonOfTheOwnAdminRole() {
		accounts.addIfAbsent(new Account("Selbst", SECRET_HASH, PasswordState.CHOSEN, Role.ADMIN, Optional.empty()));

		HttpResponse<String> response = postRole("Selbst", "{\"role\":\"trader\"}", LoginCookie.adminHeaderFor(server, "Selbst"));

		Optional<Role> role = accounts.findByNameKey("selbst").map(Account::role);
		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getBody()).isEqualTo("{\"refusal\":\"own-admin-role\"}");
		assertThat(role).contains(Role.ADMIN);
	}

	@Test
	void answersNoContentForTheRoleTheAccountHolds() {
		accounts.addIfAbsent(new Account("Gleichbleibend", SECRET_HASH, PasswordState.CHOSEN, Role.ADMIN, Optional.empty()));

		HttpResponse<String> response = postRole("Gleichbleibend", "{\"role\":\"admin\"}", LoginCookie.headerFor(server));

		Optional<Role> role = accounts.findByNameKey("gleichbleibend").map(Account::role);
		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(role).contains(Role.ADMIN);
	}

	private HttpResponse<String> postRole(String name, String body, String cookie) {
		return Unirest.post("/api/v1/admin/accounts/" + name + "/role").header("Cookie", cookie).header("Content-Type", "application/json").body(body).asString();
	}

	private String latestBankMover() {
		Map<String, Instant> latest = bank.latestTimestampPerAvatar();
		return latest.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
	}

	private static JSONObject accountNamed(JSONArray listed, String name) {
		List<JSONObject> all = new ArrayList<>();
		for (int index = 0; index < listed.length(); index++) {
			all.add(listed.getJSONObject(index));
		}
		List<JSONObject> named = all.stream().filter(account -> account.getString("name").equals(name)).collect(Collectors.toList());
		assertThat(named).hasSize(1);
		return named.get(0);
	}

	@MockBean(Configuration.class)
	Configuration configurationMock() {
		return new TestConfiguration();
	}

	public static class TestConfiguration extends Configuration {
		@Override
		public String getDatabasePath() {
			return WORKING_DB.toString();
		}
	}

	@MockBean(EvergoreDataExtractor.class)
	TestEvergoreDataExtractor testEvergoreDataExtractor() {
		return new TestEvergoreDataExtractor();
	}

	public static class TestEvergoreDataExtractor extends EvergoreDataExtractor {
		public TestEvergoreDataExtractor() {
			super(null, null, null, null, null, null, null);
		}

		@Override
		public MovementsAdded loadData() {
			return new MovementsAdded(0, 0);
		}
	}

	@MockBean(PreDatabaseConnectionHook.class)
	PreDatabaseConnectionHook databaseHook() {
		return () -> {};
	}

	@MockBean(PostCollectionHook.class)
	PostCollectionHook collectionHook() {
		return () -> {};
	}
}
