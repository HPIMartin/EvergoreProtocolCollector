package dev.schoenberg.evergore.protocolParser.rest.filter;

final class ThrottleKey {
	private ThrottleKey() {}

	static String of(String address) {
		return NetworkAddressText.networkOfIPv6(address).orElse(address);
	}
}
