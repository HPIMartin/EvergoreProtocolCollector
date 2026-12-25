package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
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
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.InMemoryRestockThresholds;
import dev.schoenberg.evergore.protocolParser.application.NewestStockReading;
import dev.schoenberg.evergore.protocolParser.application.RestockThresholds;
import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.RestockThreshold;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockHolding;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.GILDENLAGER;
import static dev.schoenberg.evergore.protocolParser.businessLogic.stock.Storage.STADTLAGER;
import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class StockWarningsControllerTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/stockWarningsController/stockWarningsController.sqlite");
	private static final String WARNINGS = "/api/v1/stock/warnings";
	private static final StockItem EISENBARREN = new StockItem("Eisenbarren", Optional.empty(), Optional.empty());
	private static final StockItem KRISTALL = new StockItem("Kristall", Optional.empty(), Optional.empty());
	private static final StockItem KURZSCHWERT_PLUS_ONE = new StockItem("Kurzschwert", Optional.of(100), Optional.of("+1"));

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = StockWarningsControllerTest.class.getResourceAsStream("/testdata.sqlite")) {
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
		((NewestStockReading) readings).holdsNothing();
		thresholds.all().forEach(threshold -> thresholds.remove(threshold.item()));
	}

	@Test
	void answersTheItemsUnderTheirThresholdInBothStoragesTogetherWithQuantityAndThreshold() {
		keepAReading(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.empty()),
				new StockHolding(GILDENLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 150, Optional.empty()),
				new StockHolding(GILDENLAGER, "Kristall", Optional.empty(), Optional.empty(), 240, Optional.empty()));
		thresholds.set(new RestockThreshold(EISENBARREN, 551));
		thresholds.set(new RestockThreshold(KRISTALL, 240));

		HttpResponse<String> response = Unirest.get(WARNINGS).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject answer = new JSONObject(response.getBody());
		assertThat(answer.keySet()).containsExactly("warnings");
		JSONArray warnings = answer.getJSONArray("warnings");
		assertThat(warnings.length()).isEqualTo(1);
		assertThat(warnings.getJSONObject(0).keySet()).containsExactlyInAnyOrder("item", "quantity", "threshold");
		assertThat(warnings.getJSONObject(0).getString("item")).isEqualTo("Eisenbarren");
		assertThat(warnings.getJSONObject(0).getInt("quantity")).isEqualTo(550);
		assertThat(warnings.getJSONObject(0).getInt("threshold")).isEqualTo(551);
	}

	@Test
	void givesTheQualityAndTheVariantOfAnItemThatHasThem() {
		keepAReading(new StockHolding(STADTLAGER, "Kurzschwert", Optional.of(100), Optional.of("+1"), 2, Optional.empty()));
		thresholds.set(new RestockThreshold(KURZSCHWERT_PLUS_ONE, 3));

		HttpResponse<String> response = Unirest.get(WARNINGS).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject warning = new JSONObject(response.getBody()).getJSONArray("warnings").getJSONObject(0);
		assertThat(warning.getInt("quality")).isEqualTo(100);
		assertThat(warning.getString("variant")).isEqualTo("+1");
	}

	@Test
	void answersAnItemNeitherStorageHoldsWithAQuantityOfZero() {
		keepAReading(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.empty()));
		thresholds.set(new RestockThreshold(KRISTALL, 100));

		HttpResponse<String> response = Unirest.get(WARNINGS).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		JSONObject warning = new JSONObject(response.getBody()).getJSONArray("warnings").getJSONObject(0);
		assertThat(warning.getString("item")).isEqualTo("Kristall");
		assertThat(warning.getInt("quantity")).isZero();
	}

	@Test
	void answersAnEmptyListWhereNothingWarnsAndBeforeAnyReadingWasKept() {
		HttpResponse<String> beforeAnyReading = Unirest.get(WARNINGS).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();
		keepAReading(new StockHolding(STADTLAGER, "Eisenbarren", Optional.empty(), Optional.empty(), 400, Optional.empty()));
		thresholds.set(new RestockThreshold(EISENBARREN, 400));
		HttpResponse<String> atTheThreshold = Unirest.get(WARNINGS).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();

		assertThat(beforeAnyReading.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(beforeAnyReading.getBody()).getJSONArray("warnings").length()).isZero();
		assertThat(atTheThreshold.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(atTheThreshold.getBody()).getJSONArray("warnings").length()).isZero();
	}

	@Test
	void answersEveryLoginAndNobodyWithoutOne() {
		HttpResponse<String> withoutALogin = Unirest.get(WARNINGS).asString();
		HttpResponse<String> withAMembersLogin = Unirest.get(WARNINGS).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();
		HttpResponse<String> withATradersLogin = Unirest.get(WARNINGS).header("Cookie", LoginCookie.traderHeaderFor(server, "Boreas")).asString();

		assertThat(withoutALogin.getStatus()).isEqualTo(401);
		assertThat(withAMembersLogin.getStatus()).isEqualTo(200);
		assertThat(withATradersLogin.getStatus()).isEqualTo(200);
	}

	private void keepAReading(StockHolding... holdings) {
		readings.keep(new StockReading(Instant.parse("2026-01-04T04:00:00Z"), 0, List.of(holdings)));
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
