package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import io.micronaut.http.HttpResponse;
import io.micronaut.http.MutableHttpRequest;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.application.ChooseNewPassword;
import dev.schoenberg.evergore.protocolParser.application.LogIn;
import dev.schoenberg.evergore.protocolParser.application.LogInOutcome;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.LoginRequest;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.NewPasswordRequest;

import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.CLIENT;
import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.PROXY;
import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.behindTheProxy;
import static dev.schoenberg.evergore.protocolParser.rest.filter.ClientSchemesForTests.postFrom;
import static org.assertj.core.api.Assertions.assertThat;

class LoginControllerTest {
	private static final String FORWARDED_PROTO = "X-Forwarded-Proto";
	private static final String SET_COOKIE = "Set-Cookie";
	private static final String SESSION = "epc_session=signed-login; Max-Age=604800; Path=/; HttpOnly; SameSite=Lax";
	private static final LoginRequest LOGIN = new LoginRequest("Aurora", "Sommer-2026!", null);
	private static final LoginRequest ADMIN_KEY_LOGIN = new LoginRequest("admin", "the-admin-key", null);
	private static final NewPasswordRequest NEW_PASSWORD = new NewPasswordRequest("Boreas", "Issued-2026!", "Sommer-2026!", null);

	@Test
	void aLoginThroughTheProxyOverHttpsGetsASecureCookie() {
		LoginController tested = controller();
		MutableHttpRequest<?> request = postFrom(PROXY).header(FORWARDED_PROTO, "https");

		HttpResponse<?> answer = tested.logIn(request, LOGIN);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION + "; Secure");
	}

	@Test
	void aLoginThroughTheProxyOverPlainHttpGetsACookieWithoutSecure() {
		LoginController tested = controller();
		MutableHttpRequest<?> request = postFrom(PROXY).header(FORWARDED_PROTO, "http");

		HttpResponse<?> answer = tested.logIn(request, LOGIN);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION);
	}

	@Test
	void aLoginFromASenderThatIsNotTheProxyClaimingHttpsGetsACookieWithoutSecure() {
		LoginController tested = controller();
		MutableHttpRequest<?> request = postFrom(CLIENT).header(FORWARDED_PROTO, "https");

		HttpResponse<?> answer = tested.logIn(request, LOGIN);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION);
	}

	@Test
	void aLoginWithTheAdminKeyThroughTheProxyOverHttpsGetsASecureCookie() {
		LoginController tested = controller();
		MutableHttpRequest<?> request = postFrom(PROXY).header(FORWARDED_PROTO, "https");

		HttpResponse<?> answer = tested.logIn(request, ADMIN_KEY_LOGIN);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION + "; Secure");
	}

	@Test
	void aLoginWithTheAdminKeyFromASenderThatIsNotTheProxyClaimingHttpsGetsACookieWithoutSecure() {
		LoginController tested = controller();
		MutableHttpRequest<?> request = postFrom(CLIENT).header(FORWARDED_PROTO, "https");

		HttpResponse<?> answer = tested.logIn(request, ADMIN_KEY_LOGIN);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION);
	}

	@Test
	void aNewPasswordThroughTheProxyOverHttpsGetsASecureCookie() {
		LoginController tested = controller();
		MutableHttpRequest<?> request = postFrom(PROXY).header(FORWARDED_PROTO, "https");

		HttpResponse<?> answer = tested.chooseNewPassword(request, NEW_PASSWORD);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION + "; Secure");
	}

	@Test
	void aNewPasswordThroughTheProxyOverPlainHttpGetsACookieWithoutSecure() {
		LoginController tested = controller();
		MutableHttpRequest<?> request = postFrom(PROXY).header(FORWARDED_PROTO, "http");

		HttpResponse<?> answer = tested.chooseNewPassword(request, NEW_PASSWORD);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION);
	}

	@Test
	void aNewPasswordFromASenderThatIsNotTheProxyClaimingHttpsGetsACookieWithoutSecure() {
		LoginController tested = controller();
		MutableHttpRequest<?> request = postFrom(CLIENT).header(FORWARDED_PROTO, "https");

		HttpResponse<?> answer = tested.chooseNewPassword(request, NEW_PASSWORD);

		assertThat(answer.getHeaders().get(SET_COOKIE)).isEqualTo(SESSION);
	}

	private static LoginController controller() {
		LogIn logIn = new LogIn(null, null, null, null) {
			@Override
			public LogInOutcome with(String name, String password) {
				return new LogInOutcome.LoggedIn("signed-login");
			}
		};
		ChooseNewPassword chooseNewPassword = new ChooseNewPassword(null, null, null, null, null, null) {
			@Override
			public LogInOutcome with(String name, String issuedPassword, String newPassword) {
				return new LogInOutcome.LoggedIn("signed-login");
			}
		};
		return new LoginController(logIn, chooseNewPassword, behindTheProxy());
	}
}
