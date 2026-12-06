package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.time.Instant;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.MutableHttpRequest;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.ChangePassword;
import dev.schoenberg.evergore.protocolParser.application.ChangePasswordOutcome;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.LoginSource;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Role;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.ChangePasswordRequest;
import dev.schoenberg.evergore.protocolParser.rest.filter.LoginAttribute;

import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.CLIENT;
import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.PROXY;
import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.behindTheProxy;
import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.postFrom;
import static org.assertj.core.api.Assertions.assertThat;

class PasswordControllerTest {
	private static final String FORWARDED_PROTO = "X-Forwarded-Proto";
	private static final String SET_COOKIE = "Set-Cookie";
	private static final String SESSION = "epc_session=fresh-login; Max-Age=604800; Path=/; HttpOnly; SameSite=Lax";
	private static final ChangePasswordRequest CHANGE = new ChangePasswordRequest("Sommer-2026!", "Winter-2026!");
	private static final Login LOGIN = new Login("Aurora", Role.MEMBER, 0, LoginSource.ACCOUNT, "id", Instant.parse("2026-01-05T10:00:00Z"), Instant.parse("2026-01-12T10:00:00Z"));

	@Test
	void aChangeThroughTheProxyOverHttpsGetsASecureCookie() {
		PasswordController tested = controller();
		MutableHttpRequest<?> request = postFrom(PROXY).header(FORWARDED_PROTO, "https");
		request.setAttribute(LoginAttribute.NAME, LOGIN);

		HttpResponse<?> answer = tested.change(request, CHANGE);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION + "; Secure");
	}

	@Test
	void aChangeThroughTheProxyOverPlainHttpGetsACookieWithoutSecure() {
		PasswordController tested = controller();
		MutableHttpRequest<?> request = postFrom(PROXY).header(FORWARDED_PROTO, "http");
		request.setAttribute(LoginAttribute.NAME, LOGIN);

		HttpResponse<?> answer = tested.change(request, CHANGE);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION);
	}

	@Test
	void aChangeFromASenderThatIsNotTheProxyClaimingHttpsGetsACookieWithoutSecure() {
		PasswordController tested = controller();
		MutableHttpRequest<?> request = postFrom(CLIENT).header(FORWARDED_PROTO, "https");
		request.setAttribute(LoginAttribute.NAME, LOGIN);

		HttpResponse<?> answer = tested.change(request, CHANGE);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION);
	}

	private static PasswordController controller() {
		ChangePassword changePassword = new ChangePassword(null, null, null, null, null, null) {
			@Override
			public ChangePasswordOutcome with(Login login, String currentPassword, String newPassword) {
				return new ChangePasswordOutcome.Changed("fresh-login");
			}
		};
		return new PasswordController(changePassword, behindTheProxy());
	}
}
