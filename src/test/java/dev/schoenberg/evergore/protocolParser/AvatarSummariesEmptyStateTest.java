package dev.schoenberg.evergore.protocolParser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import jakarta.inject.Inject;

import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import kong.unirest.Unirest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class AvatarSummariesEmptyStateTest {
	private static final Path EMPTY_DB = Paths.get("build/tmp/emptyState/emptyState.sqlite");

	static {
		silentThrow(() -> {
			Files.createDirectories(EMPTY_DB.getParent());
			Files.deleteIfExists(EMPTY_DB);
		});
	}

	private @Inject EmbeddedServer server;

	@BeforeEach
	void setup() {
		Unirest.config().verifySsl(false);
		Unirest.config().defaultBaseUrl("http://localhost:" + server.getPort());
	}

	@Test
	void theOverviewOfAnUncollectedDatabaseKeepsEveryContractFieldVisible() {
		String body = Unirest.get("/api/v1/avatars").header("Cookie", LoginCookie.headerFor(server)).asString().getBody();

		assertThat(body)
				.isEqualTo("{\"page\":0,\"size\":100,\"totalCount\":0,"
						+ "\"totals\":{\"bankWithdrawn\":0,\"bankDeposited\":0,\"storageWithdrawn\":0,\"storageDeposited\":0,\"net\":0,\"donation\":0,\"craftSubsidy\":0,\"balance\":0,\"storageValue\":0,\"huntDays\":0,\"containsStaleSums\":false},\"items\":[]}");
	}

	@MockBean(Configuration.class)
	Configuration configurationMock() {
		return new TestConfiguration();
	}

	public static class TestConfiguration extends Configuration {
		@Override
		public String getDatabasePath() {
			return EMPTY_DB.toString();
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
