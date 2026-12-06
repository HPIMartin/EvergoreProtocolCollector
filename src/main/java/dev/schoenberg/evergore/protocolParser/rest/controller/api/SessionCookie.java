package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;

public final class SessionCookie {
	public static final String NAME = "epc_session";

	static final String HEADER = "Set-Cookie";

	private static final String ATTRIBUTES = "; Path=/; HttpOnly; SameSite=Lax";
	private static final String SECURE = "; Secure";

	private SessionCookie() {}

	static String cleared(boolean secure) {
		return NAME + "=; Max-Age=0" + ATTRIBUTES + secureIf(secure);
	}

	static String holding(String loginValue, boolean secure) {
		return NAME + "=" + loginValue + "; Max-Age=" + Login.LIFETIME.toSeconds() + ATTRIBUTES + secureIf(secure);
	}

	private static String secureIf(boolean secure) {
		return secure ? SECURE : "";
	}
}
