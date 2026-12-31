package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import jakarta.inject.Inject;

import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import kong.unirest.core.GetRequest;
import kong.unirest.core.HttpResponse;
import kong.unirest.core.Unirest;
import kong.unirest.core.json.JSONArray;
import kong.unirest.core.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoginCookie;
import dev.schoenberg.evergore.protocolParser.TestClient;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.StockReadings;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourse;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockCourseReading;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockItem;
import dev.schoenberg.evergore.protocolParser.businessLogic.stock.StockReading;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class StockCourseControllerTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/stockCourseController/stockCourseController.sqlite");
	private static final String COURSE = "/api/v1/stock/course";
	private static final StockItem ZWIRN = new StockItem("Zwirn", Optional.empty(), Optional.empty());
	private static final Instant FIRST = Instant.parse("2026-01-01T05:00:00.123Z");
	private static final Instant SECOND = Instant.parse("2026-01-02T05:00:00Z");
	private static final Instant THIRD = Instant.parse("2026-01-31T12:00:00.5Z");

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = StockCourseControllerTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject StockReadings readings;

	@BeforeEach
	void setup() {
		TestClient.askFrom(server);
		held().holdsNothing();
	}

	@Test
	void answersTheReadingsNewestFirstWithBothStoragesApartAndTheMomentToTheMillisecond() {
		held().holds(ZWIRN, new StockCourseReading(THIRD, 5, 2), new StockCourseReading(SECOND, 0, 0), new StockCourseReading(FIRST, 7, 0));

		HttpResponse<String> response = askedBy("Aurora", "Zwirn", null, null);

		assertThat(response.getStatus()).isEqualTo(200);
		JSONArray answered = new JSONObject(response.getBody()).getJSONArray("readings");
		assertThat(answered.length()).isEqualTo(3);
		assertThat(answered.getJSONObject(0).keySet()).containsExactlyInAnyOrder("readAt", "stadtlager", "gildenlager");
		assertThat(Instant.parse(answered.getJSONObject(0).getString("readAt"))).isEqualTo(THIRD);
		assertThat(answered.getJSONObject(0).getInt("stadtlager")).isEqualTo(5);
		assertThat(answered.getJSONObject(0).getInt("gildenlager")).isEqualTo(2);
		assertThat(Instant.parse(answered.getJSONObject(1).getString("readAt"))).isEqualTo(SECOND);
		assertThat(answered.getJSONObject(1).getInt("stadtlager")).isZero();
		assertThat(answered.getJSONObject(1).getInt("gildenlager")).isZero();
		assertThat(Instant.parse(answered.getJSONObject(2).getString("readAt"))).isEqualTo(FIRST);
		assertThat(answered.getJSONObject(2).getInt("stadtlager")).isEqualTo(7);
	}

	@Test
	void answersTheMomentFromWhichTheCourseCountsAsRecentBesideItsReadings() {
		held().holds(ZWIRN, new StockCourseReading(THIRD, 5, 2), new StockCourseReading(FIRST, 7, 0));

		HttpResponse<String> response = askedBy("Aurora", "Zwirn", null, null);

		JSONObject answer = new JSONObject(response.getBody());
		assertThat(answer.keySet()).containsExactlyInAnyOrder("recentFrom", "readings");
		assertThat(Instant.parse(answer.getString("recentFrom"))).isEqualTo(Instant.parse("2026-01-01T12:00:00.5Z"));
	}

	@Test
	void answersABareNotFoundWhereNoKeptReadingHoldsTheItem() {
		held().holds(ZWIRN, new StockCourseReading(FIRST, 7, 0));

		HttpResponse<String> response = askedBy("Aurora", "Unobtainium", null, null);

		assertThat(response.getStatus()).isEqualTo(404);
		assertThat(response.getBody()).isEmpty();
	}

	@Test
	void answersABareNotFoundBeforeAnyReadingWasKept() {
		HttpResponse<String> response = askedBy("Aurora", "Zwirn", null, null);

		assertThat(response.getStatus()).isEqualTo(404);
		assertThat(response.getBody()).isEmpty();
	}

	@Test
	void answersABareBadRequestWithoutAnItem() {
		HttpResponse<String> response = Unirest.get(COURSE).header("Cookie", LoginCookie.memberHeaderFor(server, "Aurora")).asString();

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEmpty();
	}

	@Test
	void answersABareBadRequestForAnEmptyItem() {
		HttpResponse<String> response = askedBy("Aurora", "", null, null);

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEmpty();
	}

	@ParameterizedTest(name = "the quality \"{0}\" is no whole number")
	@ValueSource(strings = {"abc", "1.5", "", "1e3", "+5", " 5", "5 ", "99999999999", "-99999999999", "١٢", "--1"})
	void answersABareBadRequestForAQualityThatIsNoWholeNumber(String quality) {
		held().holds(ZWIRN, new StockCourseReading(FIRST, 7, 0));

		HttpResponse<String> response = askedBy("Aurora", "Zwirn", quality, null);

		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(response.getBody()).isEmpty();
	}

	@ParameterizedTest(name = "the item \"{0}\" arrives as sent")
	@ValueSource(strings = {"Käse", "Eisen barren", "Kurzschwert (Plan)", "Zwirn+1", "a&b=c", "100%", "Große Axt", "über Über"})
	void asksForTheItemAsSentWhateverCharactersItsNameHolds(String name) {
		askedBy("Aurora", name, null, null);

		assertThat(held().asked).containsExactly(new StockItem(name, Optional.empty(), Optional.empty()));
	}

	@Test
	void asksForTheQualityAndTheVariantAsSent() {
		askedBy("Aurora", "Kurzschwert", "100", "+1");

		assertThat(held().asked).containsExactly(new StockItem("Kurzschwert", Optional.of(100), Optional.of("+1")));
	}

	@Test
	void asksForAQualityOfMinusOneAsSentAndFindsNoCourseOfThePlainItem() {
		held().holds(ZWIRN, new StockCourseReading(FIRST, 7, 0));

		HttpResponse<String> response = askedBy("Aurora", "Zwirn", "-1", null);

		assertThat(held().asked).containsExactly(new StockItem("Zwirn", Optional.of(-1), Optional.empty()));
		assertThat(response.getStatus()).isEqualTo(404);
	}

	@Test
	void asksForAnEmptyVariantAsAnEmptyVariantAndFindsNoCourseOfThePlainItem() {
		held().holds(ZWIRN, new StockCourseReading(FIRST, 7, 0));

		HttpResponse<String> response = askedBy("Aurora", "Zwirn", null, "");

		assertThat(held().asked).containsExactly(new StockItem("Zwirn", Optional.empty(), Optional.of("")));
		assertThat(response.getStatus()).isEqualTo(404);
	}

	@Test
	void answersEveryLoginAndNobodyWithoutOne() {
		held().holds(ZWIRN, new StockCourseReading(FIRST, 7, 0));

		HttpResponse<String> withoutALogin = Unirest.get(COURSE).queryString("item", "Zwirn").asString();
		HttpResponse<String> withAMembersLogin = askedBy("Aurora", "Zwirn", null, null);
		HttpResponse<String> withATradersLogin = Unirest.get(COURSE).queryString("item", "Zwirn").header("Cookie", LoginCookie.traderHeaderFor(server, "Boreas")).asString();

		assertThat(withoutALogin.getStatus()).isEqualTo(401);
		assertThat(withAMembersLogin.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(withAMembersLogin.getBody()).getJSONArray("readings").getJSONObject(0).getInt("stadtlager")).isEqualTo(7);
		assertThat(withATradersLogin.getStatus()).isEqualTo(200);
	}

	private HttpResponse<String> askedBy(String member, String item, String quality, String variant) {
		GetRequest request = Unirest.get(COURSE);
		request.queryString("item", item);
		if (quality != null) {
			request.queryString("quality", quality);
		}
		if (variant != null) {
			request.queryString("variant", variant);
		}
		return request.header("Cookie", LoginCookie.memberHeaderFor(server, member)).asString();
	}

	private HeldCourse held() {
		return (HeldCourse) readings;
	}

	@MockBean(StockReadings.class)
	HeldCourse heldCourseBean() {
		return new HeldCourse();
	}

	public static class HeldCourse implements StockReadings {
		final List<StockItem> asked = new ArrayList<>();
		private StockItem held;
		private StockCourse course;

		void holds(StockItem item, StockCourseReading... newestFirst) {
			held = item;
			course = new StockCourse(List.of(newestFirst));
		}

		void holdsNothing() {
			held = null;
			course = null;
			asked.clear();
		}

		@Override
		public void keep(StockReading reading) {}

		@Override
		public Optional<StockReading> newest() {
			return Optional.empty();
		}

		@Override
		public Optional<StockReading> at(Instant readAt) {
			return Optional.empty();
		}

		@Override
		public List<Instant> moments() {
			return List.of();
		}

		@Override
		public Optional<StockCourse> courseOf(StockItem item) {
			asked.add(item);
			return item.equals(held) ? Optional.of(course) : Optional.empty();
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
