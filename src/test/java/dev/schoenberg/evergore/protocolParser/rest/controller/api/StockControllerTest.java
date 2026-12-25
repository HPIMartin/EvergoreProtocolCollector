package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoginCookie;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.InMemoryStockPageChoices;
import dev.schoenberg.evergore.protocolParser.application.LastRunStatus;
import dev.schoenberg.evergore.protocolParser.application.StockPageChoices;
import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourse;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding.COUNTED_UNDER_NONE;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class StockControllerTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/stockController/stockController.sqlite");
	private static final String NEWEST = "/api/v1/stock";
	private static final String MOMENTS = "/api/v1/stock/moments";
	private static final String LAST_FAILURE = "/api/v1/stock/last-failure";
	private static final Instant FIRST = Instant.parse("2026-01-02T04:00:00Z");
	private static final Instant SECOND = Instant.parse("2026-01-03T04:00:00Z");

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = StockControllerTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject StockReadings readings;
	private @Inject LastRunStatus lastRunStatus;
	private @Inject StockPageChoices pageChoices;

	@BeforeEach
	void setup() {
		Unirest.config().verifySsl(false);
		Unirest.config().defaultBaseUrl("http://localhost:" + server.getPort());
		kept().kept.clear();
		choices().forgetEveryChoice();
		lastRunStatus.recordStockReadingFailure(null);
	}

	@Test
	void answersTheNewestReadingWithItsMomentTheGildenkasseAndEveryHolding() {
		kept().kept.add(reading(FIRST, 2500, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12, Optional.empty())));
		kept().kept
				.add(reading(SECOND, 3000, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 5, Optional.empty()),
						new StockHolding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 250, Optional.empty())));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject answer = new JSONObject(response.getBody());
		assertThat(answer.getString("readAt")).isEqualTo("2026-01-03T04:00:00Z");
		assertThat(answer.getLong("gildenkasse")).isEqualTo(3000);
		JSONArray holdings = answer.getJSONArray("holdings");
		assertThat(holdings.length()).isEqualTo(2);
		assertThat(holdings.getJSONObject(0).getString("storage")).isEqualTo("stadtlager");
		assertThat(holdings.getJSONObject(0).getString("item")).isEqualTo("Eisenbarren");
		assertThat(holdings.getJSONObject(0).getInt("quantity")).isEqualTo(5);
		assertThat(holdings.getJSONObject(1).getString("storage")).isEqualTo("gildenlager");
		assertThat(holdings.getJSONObject(1).getString("item")).isEqualTo("Kristall");
		assertThat(holdings.getJSONObject(1).getInt("quantity")).isEqualTo(250);
	}

	@Test
	void givesTheQualityAndTheVariantOfAHoldingThatHasThem() {
		kept().kept.add(reading(FIRST, 0, new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2, Optional.empty())));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject holding = new JSONObject(response.getBody()).getJSONArray("holdings").getJSONObject(0);
		assertThat(holding.getInt("quality")).isEqualTo(100);
		assertThat(holding.getString("variant")).isEqualTo("+1");
	}

	@Test
	void givesTheCategoryOfAHoldingThatHasOne() {
		kept().kept.add(reading(FIRST, 0, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12, Optional.of("Rohstoffe"))));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject holding = new JSONObject(response.getBody()).getJSONArray("holdings").getJSONObject(0);
		assertThat(holding.getString("category")).isEqualTo("Rohstoffe");
	}

	@Test
	void leavesOutTheCategoryOfAHoldingTheGameCountsUnderNoneAndDoesNotShowIt() {
		kept().kept.add(reading(FIRST, 0, new StockHolding(STADTLAGER, "Übungsstück", Optional.empty(), Optional.empty(), 3, Optional.of(COUNTED_UNDER_NONE))));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject holding = new JSONObject(response.getBody()).getJSONArray("holdings").getJSONObject(0);
		assertThat(holding.keySet()).containsExactlyInAnyOrder("storage", "item", "quantity", "shown");
		assertThat(holding.getBoolean("shown")).isFalse();
	}

	@Test
	void leavesOutTheQualityAndTheVariantOfAHoldingThatHasNone() {
		kept().kept.add(reading(FIRST, 0, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12, Optional.empty())));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject holding = new JSONObject(response.getBody()).getJSONArray("holdings").getJSONObject(0);
		assertThat(holding.keySet()).containsExactlyInAnyOrder("storage", "item", "quantity", "shown");
	}

	@Test
	void leavesNoHoldingOutAndSaysOfEachWhetherTheStockPageShowsIt() {
		kept().kept
				.add(reading(FIRST, 0, new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 50, Optional.of("Handwerksmaterial")),
						new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.of("Rohstoffe")),
						new StockHolding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 240, Optional.empty())));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONArray holdings = new JSONObject(response.getBody()).getJSONArray("holdings");
		assertThat(holdings.length()).isEqualTo(3);
		assertThat(holdings.getJSONObject(0).getBoolean("shown")).isTrue();
		assertThat(holdings.getJSONObject(1).getBoolean("shown")).isFalse();
		assertThat(holdings.getJSONObject(2).getBoolean("shown")).isTrue();
	}

	@Test
	void saysByTheChoiceForAnItemWhetherTheStockPageShowsItInBothStorages() {
		choices().choose(new StockPageChoice(new StockItem("Eisenbarren", Optional.empty(), Optional.empty()), true));
		choices().choose(new StockPageChoice(new StockItem("Zwirn", Optional.empty(), Optional.empty()), false));
		kept().kept
				.add(reading(FIRST, 0, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.of("Rohstoffe")),
						new StockHolding(GILDENLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 100, Optional.of("Rohstoffe")),
						new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 50, Optional.of("Handwerksmaterial")),
						new StockHolding(GILDENLAGER, "Zwirn", Optional.empty(), Optional.empty(), 5, Optional.of("Handwerksmaterial"))));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONArray holdings = new JSONObject(response.getBody()).getJSONArray("holdings");
		List<Boolean> shown = shownOf(holdings);
		assertThat(shown).containsExactly(true, true, false, false);
	}

	@Test
	void saysByTheChoiceForAnItemOfItsOwnQualityAndVariantAndForNoOtherOfTheSameName() {
		choices().choose(new StockPageChoice(new StockItem("Kurzschwert", Optional.of(100), Optional.of("+1")), true));
		kept().kept
				.add(reading(FIRST, 0, new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2, Optional.of("Schwerter")),
						new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.empty(), 1, Optional.of("Schwerter")),
						new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(80), Optional.empty(), 1, Optional.of("Schwerter"))));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONArray holdings = new JSONObject(response.getBody()).getJSONArray("holdings");
		List<Boolean> shown = shownOf(holdings);
		assertThat(shown).containsExactly(true, false, false);
	}

	@Test
	void saysWhetherTheStockPageShowsEachHoldingOfAReadingAskedForByItsMomentByTheChoicesOfNow() {
		choices().choose(new StockPageChoice(new StockItem("Eisenbarren", Optional.empty(), Optional.empty()), true));
		kept().kept.add(reading(FIRST, 0, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.of("Rohstoffe"))));
		kept().kept.add(reading(SECOND, 0, new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 50, Optional.of("Rohstoffe"))));

		HttpResponse<String> response = Unirest.get(NEWEST).queryString("at", "2026-01-02T04:00:00Z").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONArray holdings = new JSONObject(response.getBody()).getJSONArray("holdings");
		List<Boolean> shown = shownOf(holdings);
		assertThat(shown).containsExactly(true);
	}

	@Test
	void showsAHoldingOfAReadingAskedForByItsMomentThatNobodyChoseForOnlyWhereItIsHandwerksmaterial() {
		kept().kept
				.add(reading(FIRST, 0, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.of("Rohstoffe")),
						new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 50, Optional.of("Handwerksmaterial"))));
		kept().kept.add(reading(SECOND, 0));

		HttpResponse<String> response = Unirest.get(NEWEST).queryString("at", "2026-01-02T04:00:00Z").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONArray holdings = new JSONObject(response.getBody()).getJSONArray("holdings");
		List<Boolean> shown = shownOf(holdings);
		assertThat(shown).containsExactly(false, true);
	}

	@Test
	void givesTheMomentOfAReadingToTheMillisecond() {
		kept().kept.add(reading(Instant.parse("2026-01-02T04:00:00.123Z"), 0));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(response.getBody()).getString("readAt")).isEqualTo("2026-01-02T04:00:00.123Z");
	}

	@Test
	void answersAReadingOfAnEmptyStockWithNoHolding() {
		kept().kept.add(reading(FIRST, 2500));

		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject answer = new JSONObject(response.getBody());
		assertThat(answer.getLong("gildenkasse")).isEqualTo(2500);
		assertThat(answer.getJSONArray("holdings").length()).isZero();
	}

	@Test
	void answersABareNotFoundWhenNoReadingIsKept() {
		HttpResponse<String> response = Unirest.get(NEWEST).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(404);
		assertThat(response.getBody()).isEmpty();
	}

	@Test
	void answersTheReadingThatStartedAtTheMomentAskedFor() {
		kept().kept.add(reading(FIRST, 2500, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 12, Optional.empty())));
		kept().kept.add(reading(SECOND, 3000, new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 5, Optional.empty())));

		HttpResponse<String> response = Unirest.get(NEWEST).queryString("at", "2026-01-02T04:00:00Z").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject answer = new JSONObject(response.getBody());
		assertThat(answer.getString("readAt")).isEqualTo("2026-01-02T04:00:00Z");
		assertThat(answer.getLong("gildenkasse")).isEqualTo(2500);
		assertThat(answer.getJSONArray("holdings").getJSONObject(0).getInt("quantity")).isEqualTo(12);
	}

	@Test
	void findsAReadingByItsMomentToTheMillisecond() {
		kept().kept.add(reading(Instant.parse("2026-01-02T04:00:00.123Z"), 2500));

		HttpResponse<String> response = Unirest.get(NEWEST).queryString("at", "2026-01-02T04:00:00.123Z").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(response.getBody()).getString("readAt")).isEqualTo("2026-01-02T04:00:00.123Z");
	}

	@Test
	void answersABareNotFoundWhenNoReadingStartedAtTheMoment() {
		kept().kept.add(reading(FIRST, 2500));

		HttpResponse<String> response = Unirest.get(NEWEST).queryString("at", "2026-01-02T04:01:00Z").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(404);
		assertThat(response.getBody()).isEmpty();
	}

	@Test
	void answersABareNotFoundForAMomentBetweenTwoMillisecondsOfAReading() {
		kept().kept.add(reading(Instant.parse("2026-01-02T04:00:00.123Z"), 2500));

		HttpResponse<String> response = Unirest.get(NEWEST).queryString("at", "2026-01-02T04:00:00.1234Z").header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(404);
	}

	@ParameterizedTest(name = "the moment \"{0}\" cannot be read")
	@ValueSource(strings = {"gestern", "", "2026-01-02", "1767326400000", "02.01.2026 05:00"})
	void answersABareBadRequestForAMomentThatCannotBeRead(String moment) {
		kept().kept.add(reading(FIRST, 2500));

		HttpResponse<String> response = Unirest.get(NEWEST).queryString("at", moment).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEmpty();
	}

	@ParameterizedTest(name = "the moment \"{0}\" lies beyond the moments a reading can have")
	@ValueSource(strings = {"+1000000000-12-31T23:59:59Z", "-1000000000-01-01T00:00:00Z", "+292278994-08-17T07:12:55.808Z", "-292275055-05-16T16:47:04.191Z"})
	void answersABareBadRequestForAMomentBeyondTheMomentsAReadingCanHave(String moment) {
		kept().kept.add(reading(FIRST, 2500));

		HttpResponse<String> response = Unirest.get(NEWEST).queryString("at", moment).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEmpty();
	}

	@ParameterizedTest(name = "the moment \"{0}\" is the edge of the moments a reading can have")
	@ValueSource(strings = {"+292278994-08-17T07:12:55.807Z", "-292275055-05-16T16:47:04.192Z"})
	void answersABareNotFoundForAMomentAtTheEdgeOfTheMomentsAReadingCanHave(String moment) {
		kept().kept.add(reading(FIRST, 2500));

		HttpResponse<String> response = Unirest.get(NEWEST).queryString("at", moment).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(404);
	}

	@Test
	void listsTheMomentsOfTheReadingsNewestFirst() {
		kept().kept.add(reading(FIRST, 0));
		kept().kept.add(reading(SECOND, 0));

		HttpResponse<String> response = Unirest.get(MOMENTS).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject answer = new JSONObject(response.getBody());
		assertThat(answer.keySet()).containsExactly("moments");
		JSONArray moments = answer.getJSONArray("moments");
		assertThat(moments.length()).isEqualTo(2);
		assertThat(moments.getString(0)).isEqualTo("2026-01-03T04:00:00Z");
		assertThat(moments.getString(1)).isEqualTo("2026-01-02T04:00:00Z");
	}

	@Test
	void listsNoMomentWhenNoReadingIsKept() {
		HttpResponse<String> response = Unirest.get(MOMENTS).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(response.getBody()).getJSONArray("moments").length()).isZero();
	}

	@Test
	void answersTheMomentOfTheLastFailedReadingToAMember() {
		lastRunStatus.recordStockReadingFailure(Instant.parse("2026-01-03T04:00:00.123Z"));

		HttpResponse<String> response = Unirest.get(LAST_FAILURE).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject answer = new JSONObject(response.getBody());
		assertThat(answer.keySet()).containsExactly("failedAt");
		assertThat(answer.getString("failedAt")).isEqualTo("2026-01-03T04:00:00.123Z");
	}

	@Test
	void answersTheMomentOfTheLastFailedReadingToTheMillisecond() {
		lastRunStatus.recordStockReadingFailure(Instant.parse("2026-01-03T04:00:00.123456789Z"));

		HttpResponse<String> response = Unirest.get(LAST_FAILURE).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(response.getBody()).getString("failedAt")).isEqualTo("2026-01-03T04:00:00.123Z");
	}

	@Test
	void answersEveryLoginAndNobodyWithoutOne() {
		kept().kept.add(reading(FIRST, 0));

		HttpResponse<String> withoutALogin = Unirest.get(NEWEST).asString();
		HttpResponse<String> withAMembersLogin = Unirest.get(NEWEST).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();
		HttpResponse<String> momentsWithAMembersLogin = Unirest.get(MOMENTS).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();

		assertThat(withoutALogin.getStatus()).isEqualTo(401);
		assertThat(withAMembersLogin.getStatus()).isEqualTo(200);
		assertThat(momentsWithAMembersLogin.getStatus()).isEqualTo(200);
	}

	private static List<Boolean> shownOf(JSONArray holdings) {
		List<Boolean> shown = new ArrayList<>();
		for (int at = 0; at < holdings.length(); at++) {
			shown.add(holdings.getJSONObject(at).getBoolean("shown"));
		}
		return shown;
	}

	private InMemoryStockPageChoices choices() {
		return (InMemoryStockPageChoices) pageChoices;
	}

	@MockBean(StockPageChoices.class)
	InMemoryStockPageChoices keptChoices() {
		return new InMemoryStockPageChoices();
	}

	private KeptReadings kept() {
		return (KeptReadings) readings;
	}

	private static StockReading reading(Instant readAt, long gildenkasse, StockHolding... holdings) {
		return new StockReading(readAt, gildenkasse, List.of(holdings));
	}

	@MockBean(StockReadings.class)
	KeptReadings keptReadings() {
		return new KeptReadings();
	}

	public static class KeptReadings implements StockReadings {
		final List<StockReading> kept = new ArrayList<>();

		@Override
		public void keep(StockReading reading) {
			kept.add(reading);
		}

		@Override
		public Optional<StockReading> newest() {
			return kept.stream().max(Comparator.comparing(StockReading::readAt));
		}

		@Override
		public Optional<StockReading> at(Instant readAt) {
			return kept.stream().filter(reading -> reading.readAt().toEpochMilli() == readAt.toEpochMilli()).findFirst();
		}

		@Override
		public List<Instant> moments() {
			return kept.stream().map(StockReading::readAt).sorted(Comparator.reverseOrder()).toList();
		}

		@Override
		public Optional<StockCourse> courseOf(StockItem item) {
			return Optional.empty();
		}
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
