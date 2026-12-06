package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.Optional;

import jakarta.inject.Singleton;

import io.micronaut.http.HttpRequest;

@Singleton
class ClientIp {
	private static final String FORWARDED_FOR = "X-Forwarded-For";

	private final ConnectionAddress connectionAddress;
	private final ReverseProxy reverseProxy;

	ClientIp(ConnectionAddress connectionAddress, ReverseProxy reverseProxy) {
		this.connectionAddress = connectionAddress;
		this.reverseProxy = reverseProxy;
	}

	String of(HttpRequest<?> request) {
		String connection = connectionAddress.of(request);
		return reverseProxy.addressIfConnectedFrom(connection).map(proxy -> lastNamedAddress(request).orElse(proxy)).orElseGet(() -> canonical(connection));
	}

	private static String canonical(String connection) {
		return NetworkAddressText.canonical(connection).orElse(connection);
	}

	private static Optional<String> lastNamedAddress(HttpRequest<?> request) {
		return LastHeaderEntry.of(request, FORWARDED_FOR).flatMap(NetworkAddressText::canonical);
	}
}
