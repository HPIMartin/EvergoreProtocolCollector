package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.time.Instant;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.MutableHttpRequest;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.LogOut;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.LoginSource;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Role;
import dev.schoenberg.evergore.protocolParser.rest.filter.LoginAttribute;

import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.CLIENT;
import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.PROXY;
import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.behindTheProxy;
import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.postFrom;
import static org.assertj.core.api.Assertions.assertThat;

class SessionControllerTest {
	private static final String FORWARDED_PROTO = "X-Forwarded-Proto";
	private static final String SET_COOKIE = "Set-Cookie";
	private static final String CLEARED = "epc_session=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax";
	private static final Login LOGIN = new Login("Aurora", Role.MEMBER, 0, LoginSource.ACCOUNT, "id", Instant.parse("2026-01-05T10:00:00Z"), Instant.parse("2026-01-12T10:00:00Z"));

	@Test
	void aLogoutThroughTheProxyOverHttpsClearsTheCookieWithSecure() {
		SessionController tested = controller();
		MutableHttpRequest<?> request = postFrom(PROXY).header(FORWARDED_PROTO, "https");
		request.setAttribute(LoginAttribute.NAME, LOGIN);

		HttpResponse<?> answer = tested.logOut(request);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(CLEARED + "; Secure");
	}

	@Test
	void aLogoutThroughTheProxyOverPlainHttpClearsTheCookieWithoutSecure() {
		SessionController tested = controller();
		MutableHttpRequest<?> request = postFrom(PROXY).header(FORWARDED_PROTO, "http");
		request.setAttribute(LoginAttribute.NAME, LOGIN);

		HttpResponse<?> answer = tested.logOut(request);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(CLEARED);
	}

	@Test
	void aLogoutFromASenderThatIsNotTheProxyClaimingHttpsClearsTheCookieWithoutSecure() {
		SessionController tested = controller();
		MutableHttpRequest<?> request = postFrom(CLIENT).header(FORWARDED_PROTO, "https");
		request.setAttribute(LoginAttribute.NAME, LOGIN);

		HttpResponse<?> answer = tested.logOut(request);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(CLEARED);
	}

	private static SessionController controller() {
		LogOut logOut = new LogOut(null, null) {
			@Override
			public void of(Login login) {}
		};
		return new SessionController(logOut, null, behindTheProxy());
	}
}
