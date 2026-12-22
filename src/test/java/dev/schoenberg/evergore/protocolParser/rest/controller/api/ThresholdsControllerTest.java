package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoginCookie;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.InMemoryRestockThresholds;
import dev.schoenberg.evergore.protocolParser.application.NewestStockReading;
import dev.schoenberg.evergore.protocolParser.application.RestockThresholds;
import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class ThresholdsControllerTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/thresholdsController/thresholdsController.sqlite");
	private static final String THRESHOLDS = "/api/v1/thresholds";
	private static final StockItem EISENBARREN = new StockItem("Eisenbarren", Optional.empty(), Optional.empty());
	private static final StockItem KURZSCHWERT_PLUS_ONE = new StockItem("Kurzschwert", Optional.of(100), Optional.of("+1"));

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = ThresholdsControllerTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject StockReadings readings;
	private @Inject RestockThresholds thresholds;

	@BeforeEach
	void setup() {
		Unirest.config().verifySsl(false);
		Unirest.config().defaultBaseUrl("http://localhost:" + server.getPort());
		thresholds.all().forEach(threshold -> thresholds.remove(threshold.item()));
		newestReading()
				.holds(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.empty()),
						new StockHolding(GILDENLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 150, Optional.empty()),
						new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2, Optional.empty()));
	}

	@Test
	void answersTheItemsThePageOffersOnceEachWithTheirThresholdsToATrader() {
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		HttpResponse<String> response = Unirest.get(THRESHOLDS).header("Cookie", LoginCookie.traderHeaderFor(server, "Boreas")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject answer = new JSONObject(response.getBody());
		assertThat(answer.keySet()).containsExactly("items");
		JSONArray items = answer.getJSONArray("items");
		assertThat(items.length()).isEqualTo(2);
		assertThat(items.getJSONObject(0).keySet()).containsExactlyInAnyOrder("item", "threshold");
		assertThat(items.getJSONObject(0).getString("item")).isEqualTo("Eisenbarren");
		assertThat(items.getJSONObject(0).getInt("threshold")).isEqualTo(600);
	}

	@Test
	void answersTheQualityAndTheVariantOfAnItemThatHasThemAndNullWhereNoThresholdIsSet() {
		HttpResponse<String> response = Unirest.get(THRESHOLDS).header("Cookie", LoginCookie.traderHeaderFor(server, "Boreas")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject kurzschwert = new JSONObject(response.getBody()).getJSONArray("items").getJSONObject(1);
		assertThat(kurzschwert.getString("item")).isEqualTo("Kurzschwert");
		assertThat(kurzschwert.getInt("quality")).isEqualTo(100);
		assertThat(kurzschwert.getString("variant")).isEqualTo("+1");
		assertThat(kurzschwert.has("threshold")).isTrue();
		assertThat(kurzschwert.isNull("threshold")).isTrue();
	}

	@Test
	void answersTheItemsOfTheNewestReadingAndNoneBeforeAReadingWasKept() {
		newestReading().holdsNothing();

		HttpResponse<String> response = Unirest.get(THRESHOLDS).header("Cookie", LoginCookie.traderHeaderFor(server, "Boreas")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(response.getBody()).getJSONArray("items").length()).isZero();
	}

	@Test
	void answersTheAdminKeysLoginAndAnAccountWithTheAdminRole() {
		HttpResponse<String> withTheAdminKey = Unirest.get(THRESHOLDS).header("Cookie", LoginCookie.headerFor(server)).asString();
		HttpResponse<String> withTheAdminRole = Unirest.get(THRESHOLDS).header("Cookie", LoginCookie.adminHeaderFor(server, "Calix")).asString();

		assertThat(withTheAdminKey.getStatus()).isEqualTo(200);
		assertThat(withTheAdminRole.getStatus()).isEqualTo(200);
	}

	@Test
	void refusesAMembersLoginTheOfferAndTheSettingForLackingTheRole() {
		HttpResponse<String> offer = Unirest.get(THRESHOLDS).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();
		HttpResponse<String> setting = put("{\"item\":\"Eisenbarren\",\"threshold\":100}", LoginCookie.memberHeaderFor(server, "Aurora"));

		assertThat(offer.getStatus()).isEqualTo(403);
		assertThat(setting.getStatus()).isEqualTo(403);
		assertThat(thresholds.all()).isEmpty();
	}

	@Test
	void refusesARequestWithoutALoginForLackingIt() {
		HttpResponse<String> offer = Unirest.get(THRESHOLDS).asString();
		HttpResponse<String> setting = Unirest.put(THRESHOLDS).header("Content-Type", "application/json").body("{\"item\":\"Eisenbarren\",\"threshold\":100}").asString();

		assertThat(offer.getStatus()).isEqualTo(401);
		assertThat(setting.getStatus()).isEqualTo(401);
		assertThat(thresholds.all()).isEmpty();
	}

	@Test
	void takesAThresholdForAnItemWithItsQualityAndVariantAndAnswersNoContent() {
		HttpResponse<String> response = put("{\"item\":\"Kurzschwert\",\"quality\":100,\"variant\":\"+1\",\"threshold\":3}", trader());

		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(thresholds.all()).containsExactly(new RestockThreshold(KURZSCHWERT_PLUS_ONE, 3));
	}

	@Test
	void changesAThresholdAndTakesTheBoundsOfOneAndAMillion() {
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		HttpResponse<String> toAMillion = put("{\"item\":\"Eisenbarren\",\"threshold\":1000000}", trader());
		HttpResponse<String> toOne = put("{\"item\":\"Eisenbarren\",\"threshold\":1}", trader());

		assertThat(toAMillion.getStatus()).isEqualTo(204);
		assertThat(toOne.getStatus()).isEqualTo(204);
		assertThat(thresholds.all()).containsExactly(new RestockThreshold(EISENBARREN, 1));
	}

	@Test
	void removesAThresholdWhereTheThresholdIsNull() {
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		HttpResponse<String> response = put("{\"item\":\"Eisenbarren\",\"threshold\":null}", trader());

		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(thresholds.all()).isEmpty();
	}

	@ParameterizedTest(name = "the threshold {0} is no whole number from 1 to 1.000.000")
	@ValueSource(strings = {"0", "-5", "1000001", "99999999999999999999", "2.5", "2.0", "1e3", "\"viel\"", "\"550\"", "true", "[550]", "{}"})
	void refusesAThresholdThatIsNoWholeNumberFromOneToAMillionAndLeavesTheThresholdsAsTheyWere(String threshold) {
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		HttpResponse<String> response = put("{\"item\":\"Eisenbarren\",\"threshold\":" + threshold + "}", trader());

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEqualTo("{\"refusal\":\"not-a-threshold\"}");
		assertThat(thresholds.all()).containsExactly(new RestockThreshold(EISENBARREN, 600));
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', value = {"an item the stock never held|{\"item\":\"Unobtainium\",\"threshold\":100}",
			"a quality the stock never held|{\"item\":\"Kurzschwert\",\"quality\":90,\"variant\":\"+1\",\"threshold\":100}",
			"a variant the stock never held|{\"item\":\"Kurzschwert\",\"quality\":100,\"threshold\":100}",
			"a removal of an item the stock never held|{\"item\":\"Unobtainium\",\"threshold\":null}"})
	void refusesAnItemThePageDoesNotOfferAndLeavesTheThresholdsAsTheyWere(String what, String body) {
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		HttpResponse<String> response = put(body, trader());

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEqualTo("{\"refusal\":\"item-not-offered\"}");
		assertThat(thresholds.all()).containsExactly(new RestockThreshold(EISENBARREN, 600));
	}

	@ParameterizedTest(name = "the body {0} is unreadable")
	@ValueSource(strings = {"this is no threshold", "{\"colour\":\"red\"}", "{\"item\":\"Eisenbarren\"}", "{\"item\":5,\"threshold\":5}", "{\"threshold\":5}",
			"{\"item\":\"Eisenbarren\",\"quality\":\"hoch\",\"threshold\":5}", "{\"item\":\"Eisenbarren\",\"quality\":2.5,\"threshold\":5}",
			"{\"item\":\"Eisenbarren\",\"variant\":5,\"threshold\":5}", "{\"item\":\"Eisenbarren\",\"variant\":[\"+1\"],\"threshold\":5}", "[5]", "5", "null", "\"Eisenbarren\""})
	void refusesABodyThatIsNoThresholdAtAllWithABareBadRequestAndLeavesTheThresholdsAsTheyWere(String body) {
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		HttpResponse<String> response = put(body, trader());

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEmpty();
		assertThat(thresholds.all()).containsExactly(new RestockThreshold(EISENBARREN, 600));
	}

	private HttpResponse<String> put(String body, String cookie) {
		return Unirest.put(THRESHOLDS).header("Content-Type", "application/json").header("Cookie", cookie).body(body).asString();
	}

	private String trader() {
		return LoginCookie.traderHeaderFor(server, "Boreas");
	}

	private NewestStockReading newestReading() {
		return (NewestStockReading) readings;
	}

	@MockBean(StockReadings.class)
	NewestStockReading newestReadingBean() {
		return new NewestStockReading();
	}

	@MockBean(RestockThresholds.class)
	InMemoryRestockThresholds heldThresholdsBean() {
		return new InMemoryRestockThresholds();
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
		public void loadData() {}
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
