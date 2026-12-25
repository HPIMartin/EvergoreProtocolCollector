package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoginCookie;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.InMemoryRestockThresholds;
import dev.schoenberg.evergore.protocolParser.application.InMemoryStockPageChoices;
import dev.schoenberg.evergore.protocolParser.application.NewestStockReading;
import dev.schoenberg.evergore.protocolParser.application.RestockThresholds;
import dev.schoenberg.evergore.protocolParser.application.StockPageChoices;
import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockPageChoice;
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
	private static final StockItem KURZSCHWERT_OF_80 = new StockItem("Kurzschwert", Optional.of(80), Optional.empty());
	private static final String SHOWN = THRESHOLDS + "/shown";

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
	private @Inject StockPageChoices choices;

	@BeforeEach
	void setup() {
		Unirest.config().verifySsl(false);
		Unirest.config().defaultBaseUrl("http://localhost:" + server.getPort());
		thresholds.all().forEach(threshold -> thresholds.remove(threshold.item()));
		heldChoices().forgetEveryChoice();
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
		assertThat(items.getJSONObject(0).keySet()).containsExactlyInAnyOrder("item", "threshold", "shown");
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

	@Test
	void answersWhetherTheStockPageShowsEachItemByTheDefaultAndNullWhereNoStorageHoldsTheItem() {
		newestReading()
				.holds(new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 50, Optional.of("Handwerksmaterial")),
						new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.of("Rohstoffe")));
		thresholds.set(new RestockThreshold(KURZSCHWERT_OF_80, 1));

		HttpResponse<String> response = Unirest.get(THRESHOLDS).header("Cookie", trader()).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONArray items = new JSONObject(response.getBody()).getJSONArray("items");
		assertThat(items.length()).isEqualTo(3);
		assertThat(items.getJSONObject(0).getString("item")).isEqualTo("Eisenbarren");
		assertThat(items.getJSONObject(0).getBoolean("shown")).isFalse();
		assertThat(items.getJSONObject(1).getString("item")).isEqualTo("Kurzschwert");
		assertThat(items.getJSONObject(1).has("shown")).isTrue();
		assertThat(items.getJSONObject(1).isNull("shown")).isTrue();
		assertThat(items.getJSONObject(2).getString("item")).isEqualTo("Zwirn");
		assertThat(items.getJSONObject(2).getBoolean("shown")).isTrue();
	}

	@Test
	void answersTheChoiceInPlaceOfTheDefaultAndNullForAnItemOnlyAThresholdHoldsEvenWhereSomeoneChoseForIt() {
		newestReading()
				.holds(new StockHolding(STADTLAGER, "Zwirn", Optional.empty(), Optional.empty(), 50, Optional.of("Handwerksmaterial")),
						new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.of("Rohstoffe")));
		thresholds.set(new RestockThreshold(KURZSCHWERT_OF_80, 1));
		choices.choose(new StockPageChoice(EISENBARREN, true));
		choices.choose(new StockPageChoice(new StockItem("Zwirn", Optional.empty(), Optional.empty()), false));
		choices.choose(new StockPageChoice(KURZSCHWERT_OF_80, true));

		HttpResponse<String> response = Unirest.get(THRESHOLDS).header("Cookie", trader()).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONArray items = new JSONObject(response.getBody()).getJSONArray("items");
		assertThat(items.getJSONObject(0).getBoolean("shown")).isTrue();
		assertThat(items.getJSONObject(1).isNull("shown")).isTrue();
		assertThat(items.getJSONObject(2).getBoolean("shown")).isFalse();
	}

	@Test
	void takesAChoiceToShowAnItemOfTheStockWithItsQualityAndVariantAndAnswersNoContent() {
		HttpResponse<String> response = put(SHOWN, "{\"item\":\"Kurzschwert\",\"quality\":100,\"variant\":\"+1\",\"shown\":true}", trader());
		List<StockPageChoice> kept = choices.all();

		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(response.getBody()).isNullOrEmpty();
		assertThat(kept).containsExactly(new StockPageChoice(KURZSCHWERT_PLUS_ONE, true));
	}

	@Test
	void takesAChoiceNotToShowAnItemAndChangesTheChoiceMadeBefore() {
		choices.choose(new StockPageChoice(EISENBARREN, true));

		HttpResponse<String> response = put(SHOWN, "{\"item\":\"Eisenbarren\",\"shown\":false}", trader());
		List<StockPageChoice> kept = choices.all();

		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(kept).containsExactly(new StockPageChoice(EISENBARREN, false));
	}

	@Test
	void takesAChoiceFromTheAdminKeysLoginAndFromAnAccountWithTheAdminRole() {
		HttpResponse<String> withTheAdminKey = put(SHOWN, "{\"item\":\"Eisenbarren\",\"shown\":true}", LoginCookie.headerFor(server));
		HttpResponse<String> withTheAdminRole = put(SHOWN, "{\"item\":\"Eisenbarren\",\"shown\":false}", LoginCookie.adminHeaderFor(server, "Calix"));
		List<StockPageChoice> kept = choices.all();

		assertThat(withTheAdminKey.getStatus()).isEqualTo(204);
		assertThat(withTheAdminRole.getStatus()).isEqualTo(204);
		assertThat(kept).containsExactly(new StockPageChoice(EISENBARREN, false));
	}

	@Test
	void leavesTheThresholdsAsTheyWereWhereAChoiceIsTaken() {
		thresholds.set(new RestockThreshold(EISENBARREN, 600));

		HttpResponse<String> response = put(SHOWN, "{\"item\":\"Eisenbarren\",\"shown\":false}", trader());
		List<RestockThreshold> held = thresholds.all();

		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(held).containsExactly(new RestockThreshold(EISENBARREN, 600));
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', value = {"an item the stock never held|{\"item\":\"Unobtainium\",\"shown\":true}",
			"a quality the stock never held|{\"item\":\"Kurzschwert\",\"quality\":90,\"variant\":\"+1\",\"shown\":true}",
			"a variant the stock never held|{\"item\":\"Kurzschwert\",\"quality\":100,\"shown\":false}",
			"an item that only holds a threshold|{\"item\":\"Kurzschwert\",\"quality\":80,\"shown\":true}"})
	void refusesAChoiceForAnItemNoStorageHoldsAndLeavesTheChoicesAsTheyWere(String what, String body) {
		thresholds.set(new RestockThreshold(KURZSCHWERT_OF_80, 1));
		choices.choose(new StockPageChoice(EISENBARREN, true));

		HttpResponse<String> response = put(SHOWN, body, trader());
		List<StockPageChoice> kept = choices.all();

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEqualTo("{\"refusal\":\"item-not-in-stock\"}");
		assertThat(kept).containsExactly(new StockPageChoice(EISENBARREN, true));
	}

	@ParameterizedTest(name = "the body {0} is unreadable")
	@ValueSource(strings = {"this is no choice", "{\"colour\":\"red\"}", "{\"item\":\"Eisenbarren\"}", "{\"item\":\"Eisenbarren\",\"shown\":null}",
			"{\"item\":\"Eisenbarren\",\"shown\":\"true\"}", "{\"item\":\"Eisenbarren\",\"shown\":\"false\"}", "{\"item\":\"Eisenbarren\",\"shown\":1}",
			"{\"item\":\"Eisenbarren\",\"shown\":0}", "{\"item\":\"Eisenbarren\",\"shown\":1.0}", "{\"item\":\"Eisenbarren\",\"shown\":\"yes\"}",
			"{\"item\":\"Eisenbarren\",\"shown\":[true]}", "{\"item\":\"Eisenbarren\",\"shown\":{}}", "{\"shown\":true}", "{\"item\":5,\"shown\":true}",
			"{\"item\":\"Eisenbarren\",\"quality\":\"hoch\",\"shown\":true}", "{\"item\":\"Eisenbarren\",\"quality\":2.5,\"shown\":true}",
			"{\"item\":\"Eisenbarren\",\"variant\":5,\"shown\":true}", "{\"item\":\"Eisenbarren\",\"variant\":[\"+1\"],\"shown\":true}", "[true]", "true", "null",
			"\"Eisenbarren\""})
	void refusesABodyThatIsNoChoiceAtAllWithABareBadRequestAndLeavesTheChoicesAsTheyWere(String body) {
		choices.choose(new StockPageChoice(EISENBARREN, true));

		HttpResponse<String> response = put(SHOWN, body, trader());
		List<StockPageChoice> kept = choices.all();

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEmpty();
		assertThat(kept).containsExactly(new StockPageChoice(EISENBARREN, true));
	}

	@ParameterizedTest(name = "the body {0} from a member's login")
	@ValueSource(strings = {"{\"item\":\"Eisenbarren\",\"shown\":false}", "this is no choice", "{\"shown\":1}"})
	void refusesAMembersLoginTheChoiceForLackingTheRoleBeforeItReadsTheBody(String body) {
		HttpResponse<String> response = put(SHOWN, body, LoginCookie.memberHeaderFor(server, "Aurora"));
		List<StockPageChoice> kept = choices.all();

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(kept).isEmpty();
	}

	@ParameterizedTest(name = "the body {0} without a login")
	@ValueSource(strings = {"{\"item\":\"Eisenbarren\",\"shown\":false}", "this is no choice", "{\"shown\":1}"})
	void refusesAChoiceWithoutALoginForLackingItBeforeItReadsTheBody(String body) {
		HttpResponse<String> response = Unirest.put(SHOWN).header("Content-Type", "application/json").body(body).asString();
		List<StockPageChoice> kept = choices.all();

		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(kept).isEmpty();
	}

	@ParameterizedTest(name = "a body sent as {0}")
	@ValueSource(strings = {"text/plain", "application/x-www-form-urlencoded", "multipart/form-data"})
	void takesNoChoiceFromABodyThatIsNotSentAsJsonAsAPageOfAnotherSiteCouldSendIt(String contentType) {
		HttpResponse<String> response = Unirest
				.put(SHOWN)
				.header("Content-Type", contentType)
				.header("Cookie", trader())
				.body("{\"item\":\"Eisenbarren\",\"shown\":true}")
				.asString();
		List<StockPageChoice> kept = choices.all();

		assertThat(response.getStatus()).isEqualTo(415);
		assertThat(kept).isEmpty();
	}

	private HttpResponse<String> put(String body, String cookie) {
		return put(THRESHOLDS, body, cookie);
	}

	private HttpResponse<String> put(String path, String body, String cookie) {
		return Unirest.put(path).header("Content-Type", "application/json").header("Cookie", cookie).body(body).asString();
	}

	private InMemoryStockPageChoices heldChoices() {
		return (InMemoryStockPageChoices) choices;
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

	@MockBean(StockPageChoices.class)
	InMemoryStockPageChoices heldChoicesBean() {
		return new InMemoryStockPageChoices();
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
