package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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

import dev.schoenberg.evergore.protocolParser.LoginCookie;
import dev.schoenberg.evergore.protocolParser.application.AccountRepository;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.Constants;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Account;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.PasswordState;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Role;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageRecord;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class AdminUsageControllerTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/adminUsageController/adminUsageController.sqlite");
	private static final String HASH = "hashed:Nutzerin";

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = AdminUsageControllerTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject AccountRepository accounts;
	private @Inject UsageRecordRepository records;

	@BeforeEach
	void setup() {
		Unirest.config().verifySsl(false);
		Unirest.config().defaultBaseUrl("http://localhost:" + server.getPort());
	}

	@Test
	void answersEachAccountsCountsInBothWindowsWithTheGuildTheAdminKeyTheFirstDayAndTheLostRecords() {
		Instant yesterday = Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS);
		Instant twoMonthsAgo = yesterday.minus(Duration.ofDays(60));
		accounts.addIfAbsent(new Account("Nutzerin", HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));
		records
				.addAll(List
						.of(record("nutzerin", yesterday, UsageKind.LOGIN), record("nutzerin", yesterday, UsageKind.PAGE_LOAD), record("nutzerin", yesterday, UsageKind.LOGOUT),
								record("nutzerin", twoMonthsAgo, UsageKind.LOGIN), record("admin", yesterday, UsageKind.LOGIN)));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/usage").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject usage = new JSONObject(response.getBody());
		assertThat(usage.keySet()).containsExactlyInAnyOrder("lastThirtyDays", "allTheTime", "recordedSince", "lostSinceStart");
		assertThat(usage.getString("recordedSince")).isEqualTo(twoMonthsAgo.atZone(Constants.APP_ZONE).toLocalDate().toString());
		assertThat(usage.getLong("lostSinceStart")).isZero();
		JSONObject recent = usage.getJSONObject("lastThirtyDays");
		assertThat(countsOf(recent, "Nutzerin")).isEqualTo(List.of(1, 1, 1, 1));
		assertThat(Instant.parse(accountNamed(recent, "Nutzerin").getJSONObject("counts").getString("latestUse"))).isEqualTo(yesterday);
		assertThat(countsOf(usage.getJSONObject("allTheTime"), "Nutzerin")).isEqualTo(List.of(2, 1, 1, 2));
		assertThat(recent.getJSONObject("guild").getInt("logins")).isEqualTo(1);
		assertThat(recent.getJSONObject("adminKey").getInt("logins")).isEqualTo(1);
	}

	@Test
	void answersEachViewAndOptionOfAnAccountInItsCountsWithTheLedgersAsOwnOrOthers() {
		Instant yesterday = Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS);
		accounts.addIfAbsent(new Account("Seherin", HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));
		records
				.addAll(List
						.of(record("seherin", yesterday, UsageKind.VIEW_OVERVIEW), record("seherin", yesterday, UsageKind.VIEW_OVERVIEW),
								record("seherin", yesterday, UsageKind.VIEW_STOCK), record("seherin", yesterday, UsageKind.VIEW_STOCK),
								record("seherin", yesterday, UsageKind.VIEW_STOCK), detailed("seherin", yesterday, UsageKind.VIEW_BANK, "Seherin"),
								detailed("seherin", yesterday, UsageKind.VIEW_BANK, "Fremd"), record("seherin", yesterday, UsageKind.VIEW_BANK),
								detailed("seherin", yesterday, UsageKind.VIEW_STORAGE, "Seherin"), detailed("seherin", yesterday, UsageKind.VIEW_STORAGE, "Fremd"),
								record("seherin", yesterday, UsageKind.VIEW_EXPLANATION), record("seherin", yesterday, UsageKind.VIEW_PASSWORD_CHANGE),
								record("seherin", yesterday, UsageKind.VIEW_ADMIN), record("seherin", yesterday, UsageKind.VIEW_NONE),
								detailed("seherin", yesterday, UsageKind.LAST_COLUMN_SWITCH, "balance"),
								detailed("seherin", yesterday, UsageKind.LAST_COLUMN_SWITCH, "contribution"),
								detailed("seherin", yesterday, UsageKind.OVERVIEW_SORT, "avatar ascending"),
								detailed("seherin", yesterday, UsageKind.LEDGER_SORT, "bank amount ascending"), detailed("seherin", yesterday, UsageKind.LEDGER_PAGE, "next")));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/usage").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject counts = accountNamed(new JSONObject(response.getBody()).getJSONObject("lastThirtyDays"), "Seherin").getJSONObject("counts");
		assertThat(counts.keySet())
				.containsExactlyInAnyOrder("logins", "pageLoads", "logouts", "daysUsed", "latestUse", "overview", "stock", "thresholds", "bankOwn", "bankOthers", "storageOwn",
						"storageOthers", "explanation", "passwordChange", "admin", "noView", "beforeDeductions", "overviewSorted", "ledgerSorted", "ledgerPaged");
		assertThat(List
				.of(counts.getInt("overview"), counts.getInt("stock"), counts.getInt("bankOwn"), counts.getInt("bankOthers"), counts.getInt("storageOwn"),
						counts.getInt("storageOthers"), counts.getInt("explanation"), counts.getInt("passwordChange"), counts.getInt("admin"), counts.getInt("noView"),
						counts.getInt("beforeDeductions"), counts.getInt("overviewSorted"), counts.getInt("ledgerSorted"), counts.getInt("ledgerPaged")))
				.containsExactly(2, 3, 1, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1);
	}

	@Test
	void answersTheViewsOfThePageThresholdsInTheCountsOfAnAccountAndInTheGuildTotals() {
		Instant yesterday = Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS);
		accounts.addIfAbsent(new Account("Haendlerin", HASH, PasswordState.CHOSEN, Role.TRADER, Optional.empty()));
		accounts.addIfAbsent(new Account("Haendler", HASH, PasswordState.CHOSEN, Role.TRADER, Optional.empty()));
		records
				.addAll(List
						.of(record("haendlerin", yesterday, UsageKind.VIEW_THRESHOLDS), record("haendlerin", yesterday, UsageKind.VIEW_THRESHOLDS),
								record("haendlerin", yesterday, UsageKind.VIEW_STOCK), record("haendler", yesterday, UsageKind.VIEW_THRESHOLDS)));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/usage").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject recent = new JSONObject(response.getBody()).getJSONObject("lastThirtyDays");
		assertThat(accountNamed(recent, "Haendlerin").getJSONObject("counts").getInt("thresholds")).isEqualTo(2);
		assertThat(accountNamed(recent, "Haendlerin").getJSONObject("counts").getInt("stock")).isEqualTo(1);
		assertThat(recent.getJSONObject("guild").getInt("thresholds")).isEqualTo(3);
	}

	@Test
	void answersForEachMemberTheLedgersOfOthersItOpenedInBothWindowsAndForNoAdminKey() {
		Instant yesterday = Instant.now().minus(Duration.ofDays(1)).truncatedTo(ChronoUnit.SECONDS);
		Instant twoMonthsAgo = yesterday.minus(Duration.ofDays(60));
		accounts.addIfAbsent(new Account("Spaeherin", HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));
		records
				.addAll(List
						.of(detailed("spaeherin", yesterday, UsageKind.VIEW_STORAGE, "Fremd"), detailed("spaeherin", yesterday, UsageKind.VIEW_BANK, "Fremd"),
								detailed("spaeherin", yesterday, UsageKind.VIEW_BANK, "Fremd"), detailed("spaeherin", yesterday, UsageKind.VIEW_BANK, "Spaeherin"),
								detailed("spaeherin", twoMonthsAgo, UsageKind.VIEW_STORAGE, "Alt"), detailed("admin", yesterday, UsageKind.VIEW_BANK, "Spaeherin")));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/usage").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject usage = new JSONObject(response.getBody());
		assertThat(ledgersOfOthersOf(usage.getJSONObject("lastThirtyDays"), "Spaeherin")).containsExactly("bank Fremd 2", "storage Fremd 1");
		assertThat(ledgersOfOthersOf(usage.getJSONObject("allTheTime"), "Spaeherin")).containsExactly("storage Alt 1", "bank Fremd 2", "storage Fremd 1");
		assertThat(ledgersOfOthersOf(usage.getJSONObject("lastThirtyDays"), "admin")).isEmpty();
	}

	@Test
	void answersAnAccountWithoutRecordsWithZerosAndNoLatestUse() {
		accounts.addIfAbsent(new Account("Zaungast", HASH, PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));

		HttpResponse<String> response = Unirest.get("/api/v1/admin/usage").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject recent = new JSONObject(response.getBody()).getJSONObject("lastThirtyDays");
		assertThat(countsOf(recent, "Zaungast")).isEqualTo(List.of(0, 0, 0, 0));
		JSONObject counts = accountNamed(recent, "Zaungast").getJSONObject("counts");
		assertThat(List.of(counts.has("latestUse"), counts.isNull("latestUse"))).isEqualTo(List.of(true, true));
	}

	private static UsageRecord detailed(String account, Instant at, UsageKind what, String detail) {
		return new UsageRecord(account, at, what, Optional.of(detail));
	}

	private static UsageRecord record(String account, Instant at, UsageKind what) {
		return new UsageRecord(account, at, what, Optional.empty());
	}

	private static List<Integer> countsOf(JSONObject window, String name) {
		JSONObject counts = accountNamed(window, name).getJSONObject("counts");
		return List.of(counts.getInt("logins"), counts.getInt("pageLoads"), counts.getInt("logouts"), counts.getInt("daysUsed"));
	}

	private static List<String> ledgersOfOthersOf(JSONObject window, String member) {
		JSONArray listed = window.getJSONArray("ledgersOfOthers");
		List<String> ledgers = new ArrayList<>();
		for (int index = 0; index < listed.length(); index++) {
			JSONObject entry = listed.getJSONObject(index);
			if (entry.getString("member").equals(member)) {
				JSONArray opened = entry.getJSONArray("ledgers");
				for (int position = 0; position < opened.length(); position++) {
					JSONObject ledger = opened.getJSONObject(position);
					ledgers.add(ledger.getString("ledger") + " " + ledger.getString("avatar") + " " + ledger.getInt("count"));
				}
			}
		}
		return ledgers;
	}

	private static JSONObject accountNamed(JSONObject window, String name) {
		JSONArray listed = window.getJSONArray("accounts");
		List<JSONObject> named = new ArrayList<>();
		for (int index = 0; index < listed.length(); index++) {
			if (listed.getJSONObject(index).getString("name").equals(name)) {
				named.add(listed.getJSONObject(index));
			}
		}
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
