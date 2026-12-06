package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.helper.config.ReverseProxyConfiguration;

final class ReverseProxy {
	private final Optional<String> address;

	ReverseProxy(Optional<String> address) {
		this.address = address;
	}

	static ReverseProxy from(ReverseProxyConfiguration configuration) {
		return new ReverseProxy(configuration.address().flatMap(NetworkAddressText::canonical));
	}

	Optional<String> addressIfConnectedFrom(String connectionAddress) {
		if (address.equals(NetworkAddressText.canonical(connectionAddress))) {
			return address;
		}
		return Optional.empty();
	}
}
