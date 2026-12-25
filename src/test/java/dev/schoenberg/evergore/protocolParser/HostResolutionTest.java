package dev.schoenberg.evergore.protocolParser;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import jakarta.inject.Inject;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.MutableHttpRequest;
import io.micronaut.http.server.util.HttpHostResolver;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
class HostResolutionTest {
	private static final Path WORKING_DB = Paths.get("build/tmp/hostResolution/hostResolution.sqlite");
	private static final String OWN_HOST = "evergore.example";
	private static final String FOREIGN_HOST = "attacker.example";

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = HostResolutionTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject HttpHostResolver tested;

	@Test
	void resolvesTheHostFromTheHostHeader() {
		MutableHttpRequest<?> request = HttpRequest.GET("/").header("Host", OWN_HOST);

		String resolved = tested.resolve(request);

		assertThat(resolved).contains(OWN_HOST);
	}

	@Test
	void doesNotLetAClientsXForwardedHostChangeTheResolvedHost() {
		MutableHttpRequest<?> request = HttpRequest.GET("/").header("Host", OWN_HOST).header("X-Forwarded-Host", FOREIGN_HOST);

		String resolved = tested.resolve(request);

		assertThat(resolved).contains(OWN_HOST).doesNotContain(FOREIGN_HOST);
	}

	@Test
	void doesNotLetAClientsForwardedHeaderChangeTheResolvedHost() {
		MutableHttpRequest<?> request = HttpRequest.GET("/").header("Host", OWN_HOST).header("Forwarded", "host=" + FOREIGN_HOST + ";proto=https");

		String resolved = tested.resolve(request);

		assertThat(resolved).contains(OWN_HOST).doesNotContain(FOREIGN_HOST);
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
