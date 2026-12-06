package dev.schoenberg.evergore.protocolParser.rest.filter;

import jakarta.inject.Singleton;

import io.micronaut.http.HttpRequest;

@Singleton
public class ClientScheme {
	private static final String FORWARDED_PROTO = "X-Forwarded-Proto";
	private static final String HTTPS = "https";

	private final ConnectionAddress connectionAddress;
	private final ReverseProxy reverseProxy;

	ClientScheme(ConnectionAddress connectionAddress, ReverseProxy reverseProxy) {
		this.connectionAddress = connectionAddress;
		this.reverseProxy = reverseProxy;
	}

	public boolean isHttps(HttpRequest<?> request) {
		return reverseProxy.addressIfConnectedFrom(connectionAddress.of(request)).isPresent()
				&& LastHeaderEntry.of(request, FORWARDED_PROTO).filter(HTTPS::equalsIgnoreCase).isPresent();
	}
}
