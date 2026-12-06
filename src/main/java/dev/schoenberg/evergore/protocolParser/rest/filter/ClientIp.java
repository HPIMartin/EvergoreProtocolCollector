package dev.schoenberg.evergore.protocolParser.rest.filter;

import jakarta.inject.Singleton;

import io.micronaut.http.HttpRequest;

@Singleton
class ClientIp {
	private final ConnectionAddress connectionAddress;

	ClientIp(ConnectionAddress connectionAddress) {
		this.connectionAddress = connectionAddress;
	}

	String of(HttpRequest<?> request) {
		return connectionAddress.of(request);
	}
}
