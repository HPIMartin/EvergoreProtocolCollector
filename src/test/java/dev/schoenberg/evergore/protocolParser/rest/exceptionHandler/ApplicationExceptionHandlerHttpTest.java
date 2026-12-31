package dev.schoenberg.evergore.protocolParser.rest.exceptionHandler;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import jakarta.inject.Inject;

import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import kong.unirest.core.HttpResponse;
import kong.unirest.core.Unirest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoginCookie;
import dev.schoenberg.evergore.protocolParser.RawHttpClient;
import dev.schoenberg.evergore.protocolParser.TestClient;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class ApplicationExceptionHandlerHttpTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/exceptionHandlerHttp/exceptionHandlerHttp.sqlite");
	private static final String UNKNOWN_AVATAR = "definitely-unknown";
	private static final String UNKNOWN_AVATAR_WITH_CONTROL_CHARACTERS = "unknown%0D%0AInjected:%20header";

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = ApplicationExceptionHandlerHttpTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;

	@BeforeEach
	void setup() {
		TestClient.askFrom(server);
	}

	@Test
	void theNotFoundReasonPhraseDoesNotEchoTheRequestedAvatar() {
		String request = "GET " + bankPageOf(UNKNOWN_AVATAR) + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nCookie: " + LoginCookie.headerFor(server) + "\r\n\r\n";

		String answer = new RawHttpClient(server.getPort()).answerUntilTheServerCloses(request);

		assertThat(answer).startsWith("HTTP/1.1 404 Not Found\r\n");
	}

	@Test
	void unknownAvatarCarryingControlCharactersAnswersNotFoundInsteadOfAServerError() {
		HttpResponse<String> response = Unirest.get(bankPageOf(UNKNOWN_AVATAR_WITH_CONTROL_CHARACTERS)).header("Cookie", LoginCookie.headerFor(server)).asString();

		assertThat(response.getStatus()).isEqualTo(404);
	}

	private static String bankPageOf(String avatar) {
		return "/api/v1/avatars/" + avatar + "/bank";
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
