package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.Optional;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class NetworkAddressTextTest {
	@ParameterizedTest
	@CsvSource({"192.0.2.10,192.0.2.10", "0.0.0.0,0.0.0.0", "255.255.255.255,255.255.255.255", "203.0.113.8,203.0.113.8"})
	void anIPv4DottedQuadIsItsOwnCanonicalText(String text, String expected) {
		Optional<String> canonical = NetworkAddressText.canonical(text);

		assertThat(canonical).contains(expected);
	}

	@ParameterizedTest
	@CsvSource({"2001:db8::10,2001:db8::10", "2001:DB8:0:0:0:0:0:8,2001:db8::8", "2001:0db8:0000:0000:0000:0000:0000:0008,2001:db8::8", "2001:db8:0:0:1:0:0:1,2001:db8::1:0:0:1",
			"2001:db8:0:1:0:0:0:1,2001:db8:0:1::1", "2001:db8:0:1:1:1:1:1,2001:db8:0:1:1:1:1:1", "2001:db8::0:1,2001:db8::1", "0:0:0:0:0:0:0:1,::1", "::1,::1", "::,::",
			"0:0:0:0:0:0:0:0,::", "1::,1::", "1:2:3:4:5:6:7::,1:2:3:4:5:6:7:0", "::2:3:4:5:6:7:8,0:2:3:4:5:6:7:8"})
	void anIPv6LiteralIsWrittenInTheCompressedLowerCaseForm(String text, String expected) {
		Optional<String> canonical = NetworkAddressText.canonical(text);

		assertThat(canonical).contains(expected);
	}

	@ParameterizedTest
	@ValueSource(strings = {"proxy.example", "localhost", "192.0.2.0/24", "192.0.2.10, 192.0.2.11", "not-an-address", "192.0.2", "192.0.2.", "192.0.2.10.1", "256.0.2.10",
			"192.0.2.10:8080", "[2001:db8::10]:8080", "[2001:db8::10]", "192.0.2.010", "192.0.02.10", " 192.0.2.10", "192.0.2.10 ", "192. 0.2.10", "+192.0.2.10", "192.0.2.-10",
			"192.0.2.1a", "１９２.0.2.10", "192.0.2.10\n", "", " ", "2001:db8::10%eth0", "2001:db8::10%1", "2001:db8:::10", "2001:db8::10::1", ":2001:db8::10", "2001:db8::10:",
			"2001:db8:0:0:0:0:0:0:8", "2001:db8:0:0:0:0:8", "12345::1", "2001:db8::g", "2001:db8::10/64", " 2001:db8::10", "2001:db8::10 ", "2001:db8::1:2:3:4:5:6:7"})
	void anythingElseIsNoNetworkAddress(String text) {
		Optional<String> canonical = NetworkAddressText.canonical(text);

		assertThat(canonical).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"::ffff:192.0.2.1", "::ffff:c000:201", "0:0:0:0:0:ffff:c000:201", "0000:0000:0000:0000:0000:FFFF:C000:0201", "::FFFF:c000:201"})
	void anIPv4MappedIPv6AddressIsNoNetworkAddressInAnySpelling(String text) {
		Optional<String> canonical = NetworkAddressText.canonical(text);

		assertThat(canonical).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"99999999999.0.0.1", "2147483648.0.0.1", "0.0.0.99999999999"})
	void anOverlongDecimalPartIsNoNetworkAddress(String text) {
		Optional<String> canonical = NetworkAddressText.canonical(text);

		assertThat(canonical).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"1:2:3:4::5:6:7:8", "::1:2:3:4:5:6:7:8", "1:2:3:4:5:6:7:8::"})
	void eightGroupsBesideACompressionAreNoNetworkAddress(String text) {
		Optional<String> canonical = NetworkAddressText.canonical(text);

		assertThat(canonical).isEmpty();
	}
}
