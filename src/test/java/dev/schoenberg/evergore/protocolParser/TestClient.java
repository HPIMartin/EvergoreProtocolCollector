package dev.schoenberg.evergore.protocolParser;

import java.net.http.HttpClient.Version;

import io.micronaut.runtime.server.EmbeddedServer;
import kong.unirest.core.GetRequest;
import kong.unirest.core.HttpRequestWithBody;
import kong.unirest.core.Unirest;

public final class TestClient {

	private static final Version WITHOUT_AN_OFFER_OF_HTTP_2 = Version.HTTP_1_1;
	private static final int HANG_GUARD_MILLIS = 60_000;

	private TestClient() {}

	public static void askFrom(EmbeddedServer server) {
		Unirest.config().version(WITHOUT_AN_OFFER_OF_HTTP_2).requestTimeout(HANG_GUARD_MILLIS).defaultBaseUrl("http://localhost:" + server.getPort());
	}

	public static GetRequest getFrom(String fullAddress) {
		return Unirest.get(fullAddress).version(WITHOUT_AN_OFFER_OF_HTTP_2).requestTimeout(HANG_GUARD_MILLIS);
	}

	public static HttpRequestWithBody postTo(String fullAddress) {
		return Unirest.post(fullAddress).version(WITHOUT_AN_OFFER_OF_HTTP_2).requestTimeout(HANG_GUARD_MILLIS);
	}
}
