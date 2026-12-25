package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.inject.Inject;

import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import kong.unirest.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoginCookie;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordReader;
import dev.schoenberg.evergore.protocolParser.application.UsageRecordRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageRecord;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class UsageNoticeControllerTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/usageNoticeController/usageNoticeController.sqlite");
	private static final String ME = "/api/v1/me";
	private static final String NOTICE = "/api/v1/usage/notice";

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = UsageNoticeControllerTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject UsageRecordRepository records;
	private @Inject UsageRecordReader reader;

	@BeforeEach
	void setup() {
		Unirest.config().verifySsl(false);
		Unirest.config().defaultBaseUrl("http://localhost:" + server.getPort());
	}

	@Test
	void saysInMeThatTheNoticeStandsForAMemberWhoHasNotAnsweredIt() {
		HttpResponse<String> response = Unirest.get(ME).header("Cookie", LoginCookie.memberHeaderFor(server, "Ahnungslos")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(response.getBody()).opt("notice")).isEqualTo(true);
	}

	@Test
	void saysInMeThatTheNoticeStandsNoMoreOnceTheMemberHasAnsweredIt() {
		records.addAll(List.of(new UsageRecord("verstanden", Instant.parse("2026-11-27T10:00:00Z"), UsageKind.NOTICE_UNDERSTOOD, Optional.empty())));

		HttpResponse<String> response = Unirest.get(ME).header("Cookie", LoginCookie.memberHeaderFor(server, "Verstanden")).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(response.getBody()).opt("notice")).isEqualTo(false);
	}

	@Test
	void saysInMeThatTheNoticeStandsNotForTheAdminKey() {
		HttpResponse<String> response = Unirest.get(ME).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(200);
		assertThat(new JSONObject(response.getBody()).opt("notice")).isEqualTo(false);
	}

	@Test
	void takesTheAnswerOfAMemberAndTheNoticeStandsNoMore() {
		String cookie = LoginCookie.memberHeaderFor(server, "Antwortend");

		HttpResponse<String> response = Unirest.post(NOTICE).header("Cookie", cookie).asString();

		HttpResponse<String> me = Unirest.get(ME).header("Cookie", cookie).asString();
		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(new JSONObject(me.getBody()).opt("notice")).isEqualTo(false);
		assertThat(answersOf("antwortend")).isEqualTo(1);
	}

	@Test
	void takesASecondAnswerOfTheSameAccountAndKeepsNoSecondRecord() {
		String cookie = LoginCookie.memberHeaderFor(server, "Zweifach");
		Unirest.post(NOTICE).header("Cookie", cookie).asString();

		HttpResponse<String> second = Unirest.post(NOTICE).header("Cookie", LoginCookie.memberHeaderFor(server, "ZWEIFACH")).asString();

		assertThat(second.getStatus()).isEqualTo(204);
		assertThat(answersOf("zweifach")).isEqualTo(1);
	}

	@Test
	void refusesTheAnswerOfTheAdminKeyWith403AndKeepsNothing() {
		HttpResponse<String> response = Unirest.post(NOTICE).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getBody()).isNullOrEmpty();
		assertThat(answersOf("admin")).isZero();
	}

	@ParameterizedTest
	@ValueSource(strings = {NOTICE, NOTICE + "/", "/assets/../api/v1/usage/notice"})
	void refusesAnAnswerWithoutALoginWith401(String address) {
		HttpResponse<String> response = Unirest.post(address).asString();

		assertThat(response.getStatus()).isEqualTo(401);
	}

	private int answersOf(String account) {
		return reader.countsSince(Instant.EPOCH).getOrDefault(account, Map.of()).getOrDefault(UsageKind.NOTICE_UNDERSTOOD, 0);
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
