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
class AdminStatusEmptyStateEndpointTest {

	private static final Path EMPTY_DB = Paths.get("build/tmp/adminStatusEmptyState/adminStatusEmptyState.sqlite");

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
	void anUncollectedDatabaseReportsNoFactsYet() {
		String body = Unirest.get("/api/v1/admin/status").header("Cookie", LoginCookie.headerFor(server)).asString().getBody();

		assertThat(body)
				.isEqualTo("{\"lastUpdated\":null,\"lastSuccessfulScrape\":null,\"lastScrapeFailure\":null,"
						+ "\"lastSuccessfulRecompute\":null,\"lastRecomputeFailure\":null,\"lastStockReadingFailure\":null,\"unknownItemNames\":[],\"failedAvatarNames\":[],"
						+ "\"roundTrips\":[],\"roundTripAbstentions\":[],\"collectionRunningSince\":null,\"nextCollectionFrom\":null,\"collections\":[]}");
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
