package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.Map;

import jakarta.inject.Inject;

import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoginCookie;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordQueue;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordReader;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class UsageEventsControllerTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/usageEventsController/usageEventsController.sqlite");
	private static final String EVENTS = "/api/v1/usage/events";

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = UsageEventsControllerTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject UsageRecordQueue queue;
	private @Inject UsageRecordReader records;

	@BeforeEach
	void setup() {
		Unirest.config().verifySsl(false);
		Unirest.config().defaultBaseUrl("http://localhost:" + server.getPort());
	}

	@Test
	void takesAReportOfAMemberAndCountsItUnderTheFoldedNameOfTheLogin() {
		HttpResponse<String> response = report(LoginCookie.memberHeaderFor(server, "Meldeklara"), "{\"view\":\"overview\"}");

		queue.awaitWritten();
		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(countsOf("meldeklara", UsageKind.VIEW_OVERVIEW)).isEqualTo(1);
	}

	@Test
	void countsAReportOfTheAdminKeyUnderAdmin() {
		int before = countsOf("admin", UsageKind.VIEW_ADMIN);

		HttpResponse<String> response = report(LoginCookie.headerFor(server), "{\"view\":\"admin\"}");

		queue.awaitWritten();
		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(countsOf("admin", UsageKind.VIEW_ADMIN)).isEqualTo(before + 1);
	}

	@ParameterizedTest
	@ValueSource(strings = {"{\"view\":\"kalender\"}", "{\"view\":\"overview\",\"at\":\"2020-01-01T00:00:00Z\"}", "{}", "[]", "\"overview\"", "{\"view\":1}", "{\"view\":null}",
			"{\"view\":[\"overview\"]}", "{\"view\":{\"name\":\"overview\"}}", "not json", "{\"view\":\"overview\""})
	void refusesWhatThePageNeverSendsAsUnreadableAndCountsNothing(String body) {
		HttpResponse<String> response = report(LoginCookie.memberHeaderFor(server, "Abgelehnte"), body);

		queue.awaitWritten();
		assertThat(response.getStatus()).isEqualTo(400);
		assertThat(records.countsSince(Instant.EPOCH)).doesNotContainKey("abgelehnte");
	}

	@Test
	void refusesAnEmptyBodyAsUnreadable() {
		HttpResponse<String> response = report(LoginCookie.memberHeaderFor(server, "Abgelehnte"), "");

		assertThat(response.getStatus()).isEqualTo(400);
	}

	@Test
	void refusesAReportWithoutALogin() {
		HttpResponse<String> response = Unirest.post(EVENTS).header("Content-Type", "application/json").body("{\"view\":\"overview\"}").asString();

		assertThat(response.getStatus()).isEqualTo(401);
	}

	private HttpResponse<String> report(String cookie, String body) {
		return Unirest.post(EVENTS).header("Cookie", cookie).header("Content-Type", "application/json").body(body).asString();
	}

	private int countsOf(String account, UsageKind kind) {
		return records.countsSince(Instant.EPOCH).getOrDefault(account, Map.of()).getOrDefault(kind, 0);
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
