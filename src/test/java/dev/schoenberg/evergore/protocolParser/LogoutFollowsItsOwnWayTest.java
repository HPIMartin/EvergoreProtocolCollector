package dev.schoenberg.evergore.protocolParser;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.inject.Inject;

import io.micronaut.context.ApplicationContext;
import io.micronaut.context.annotation.Property;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.annotation.MockBean;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import kong.unirest.HttpResponse;
import kong.unirest.Unirest;
import kong.unirest.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.AccountRepository;
import dev.schoenberg.evergore.protocolParser.application.EvergoreDataExtractor;
import dev.schoenberg.evergore.protocolParser.application.PasswordHasher;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Account;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.PasswordState;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Role;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankEntry;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepository;
import dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType;
import dev.schoenberg.evergore.protocolParser.businessLogic.collection.MovementsAdded;
import dev.schoenberg.evergore.protocolParser.dataExtraction.PostCollectionHook;
import dev.schoenberg.evergore.protocolParser.database.PreDatabaseConnectionHook;
import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

import static dev.schoenberg.evergore.protocolParser.helper.exceptionWrapper.ExceptionWrapper.silentThrow;
import static org.assertj.core.api.Assertions.assertThat;

@MicronautTest
@Property(name = "evergore.reverse-proxy.address", value = LogoutFollowsItsOwnWayTest.THE_TEST_CLIENTS_ADDRESS)
class LogoutFollowsItsOwnWayTest {
	static final String THE_TEST_CLIENTS_ADDRESS = "127.0.0.1";

	private static final Path WORKING_DB = Paths.get("build/tmp/logoutFollowsItsOwnWay/logoutFollowsItsOwnWay.sqlite");
	private static final Instant NOW = Instant.parse("2026-01-05T10:00:00Z");
	private static final String PASSWORD = "Sommer-2026!";
	private static final String SET_COOKIE = "Set-Cookie";
	private static final String FORWARDED_PROTO = "X-Forwarded-Proto";
	private static final String CLEARED = "epc_session=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax";

	static {
		silentThrow(() -> {
			Files.createDirectories(WORKING_DB.getParent());
			Files.deleteIfExists(WORKING_DB);
			try (InputStream src = LogoutFollowsItsOwnWayTest.class.getResourceAsStream("/testdata.sqlite")) {
				Files.copy(src, WORKING_DB);
			}
		});
	}

	private @Inject EmbeddedServer server;
	private @Inject ApplicationContext context;

	@BeforeEach
	void setup() {
		holdAccount("Aurora");
	}

	@Test
	void aLogoutOverPlainHttpOfALoginMadeOverHttpsClearsTheCookieWithoutSecure() {
		String login = loginThroughTheProxyOver("https");

		HttpResponse<String> response = logOutThroughTheProxyOver("http", login);

		assertThat(response.getHeaders().getFirst(SET_COOKIE)).isEqualTo(CLEARED);
	}

	@Test
	void aLogoutOverHttpsOfALoginMadeOverPlainHttpClearsTheCookieWithSecure() {
		String login = loginThroughTheProxyOver("http");

		HttpResponse<String> response = logOutThroughTheProxyOver("https", login);

		assertThat(response.getHeaders().getFirst(SET_COOKIE)).isEqualTo(CLEARED + "; Secure");
	}

	private String loginThroughTheProxyOver(String scheme) {
		String body = new JSONObject(Map.of("name", "Aurora", "password", PASSWORD)).toString();
		HttpResponse<String> response = Unirest.post(url("/api/v1/login")).header(FORWARDED_PROTO, scheme).header("Content-Type", "application/json").body(body).asString();
		String setCookie = response.getHeaders().getFirst(SET_COOKIE);
		return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
	}

	private HttpResponse<String> logOutThroughTheProxyOver(String scheme, String login) {
		return Unirest.post(url("/api/v1/logout")).header(FORWARDED_PROTO, scheme).header("Cookie", "epc_session=" + login).asString();
	}

	private String url(String path) {
		return "http://" + THE_TEST_CLIENTS_ADDRESS + ":" + server.getPort() + path;
	}

	private void holdAccount(String avatar) {
		Account account = new Account(avatar, context.getBean(PasswordHasher.class).hash(PASSWORD), PasswordState.CHOSEN, Role.MEMBER, Optional.empty());
		boolean added = context.getBean(AccountRepository.class).addIfAbsent(account);
		if (added) {
			context.getBean(BankRepository.class).add(List.of(new BankEntry(NOW, avatar, 1, TransferType.EINLAGERUNG)));
		}
	}

	@MockBean(Clock.class)
	Clock clock() {
		return Clock.fixed(NOW, ZoneOffset.UTC);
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
