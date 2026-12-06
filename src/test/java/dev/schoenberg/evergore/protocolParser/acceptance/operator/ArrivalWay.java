package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.rest.filter.AcceptanceConnectionAddress;

public enum ArrivalWay {
	THROUGH_THE_PROXY_OVER_HTTPS("through the reverse proxy over HTTPS", Optional.of("https")),
	THROUGH_THE_PROXY_OVER_PLAIN_HTTP("through the reverse proxy over plain HTTP", Optional.of("http")),
	DIRECTLY_AT_THE_SERVICE("directly at the service", Optional.empty());

	public static final String PHRASES = "through the reverse proxy over HTTPS|through the reverse proxy over plain HTTP|directly at the service";

	private static final String A_MEMBER = "203.0.113.7";
	private static final String FORWARDED_FOR = "X-Forwarded-For";
	private static final String FORWARDED_PROTO = "X-Forwarded-Proto";

	private final String phrase;
	private final Optional<String> protoTheProxySays;

	ArrivalWay(String phrase, Optional<String> protoTheProxySays) {
		this.phrase = phrase;
		this.protoTheProxySays = protoTheProxySays;
	}

	public static ArrivalWay of(String phrase) {
		return Arrays
				.stream(values())
				.filter(way -> way.phrase.equals(phrase))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("No way of arriving is called " + phrase));
	}

	public Map<String, String> headers(String proxyAddress) {
		Map<String, String> headers = new HashMap<>();
		if (protoTheProxySays.isEmpty()) {
			headers.put(AcceptanceConnectionAddress.HEADER, A_MEMBER);
			return headers;
		}
		headers.put(AcceptanceConnectionAddress.HEADER, proxyAddress);
		headers.put(FORWARDED_FOR, A_MEMBER);
		headers.put(FORWARDED_PROTO, protoTheProxySays.get());
		return headers;
	}
}
