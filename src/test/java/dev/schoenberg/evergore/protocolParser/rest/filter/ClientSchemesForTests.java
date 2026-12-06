package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.Optional;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.MutableHttpRequest;

import dev.schoenberg.evergore.protocolParser.helper.config.ReverseProxyConfiguration;

public final class ClientSchemesForTests {
	public static final String PROXY = "192.0.2.10";
	public static final String CLIENT = "203.0.113.7";

	private static final String CONNECTION = "X-Test-Connection";
	private static final ConnectionAddress CONNECTION_IN_HEADER = new ConnectionAddress() {
		@Override
		String of(HttpRequest<?> request) {
			return request.getHeaders().get(CONNECTION);
		}
	};

	private ClientSchemesForTests() {}

	public static ClientScheme behindTheProxy() {
		return new ClientScheme(CONNECTION_IN_HEADER, ReverseProxy.from(new ReverseProxyConfiguration(Optional.of(PROXY))));
	}

	public static MutableHttpRequest<?> postFrom(String connection) {
		return HttpRequest.POST("/", "").header(CONNECTION, connection);
	}
}
