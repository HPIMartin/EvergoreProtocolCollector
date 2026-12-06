package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.List;
import java.util.Optional;

import jakarta.inject.Singleton;

import io.micronaut.http.HttpRequest;

@Singleton
class ClientIp {
	private static final String FORWARDED_FOR = "X-Forwarded-For";
	private static final char ENTRY_SEPARATOR = ',';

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
		List<String> lines = request.getHeaders().getAll(FORWARDED_FOR);
		if (lines.isEmpty()) {
			return Optional.empty();
		}
		String lastLine = lines.getLast();
		String lastEntry = lastLine.substring(lastLine.lastIndexOf(ENTRY_SEPARATOR) + 1);
		return NetworkAddressText.canonical(withoutPadding(lastEntry));
	}

	private static String withoutPadding(String entry) {
		int start = 0;
		int end = entry.length();
		while (start < end && isPadding(entry.charAt(start))) {
			start++;
		}
		while (end > start && isPadding(entry.charAt(end - 1))) {
			end--;
		}
		return entry.substring(start, end);
	}

	private static boolean isPadding(char character) {
		return character == ' ' || character == '\t';
	}
}
