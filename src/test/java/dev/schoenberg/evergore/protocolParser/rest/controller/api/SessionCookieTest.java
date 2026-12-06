package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SessionCookieTest {
	private static final String LOGIN = "signed-login";

	@Test
	void aCookieHoldingALoginIsMarkedSecureWhereTheRequestCameOverHttps() {
		String cookie = SessionCookie.holding(LOGIN, true);

		assertThat(cookie).isEqualTo("epc_session=signed-login; Max-Age=604800; Path=/; HttpOnly; SameSite=Lax; Secure");
	}

	@Test
	void aCookieHoldingALoginIsNotMarkedSecureWhereTheRequestDidNotComeOverHttps() {
		String cookie = SessionCookie.holding(LOGIN, false);

		assertThat(cookie).isEqualTo("epc_session=signed-login; Max-Age=604800; Path=/; HttpOnly; SameSite=Lax");
	}

	@Test
	void aClearingCookieIsMarkedSecureWhereTheRequestCameOverHttps() {
		String cookie = SessionCookie.cleared(true);

		assertThat(cookie).isEqualTo("epc_session=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax; Secure");
	}

	@Test
	void aClearingCookieIsNotMarkedSecureWhereTheRequestDidNotComeOverHttps() {
		String cookie = SessionCookie.cleared(false);

		assertThat(cookie).isEqualTo("epc_session=; Max-Age=0; Path=/; HttpOnly; SameSite=Lax");
	}
}
