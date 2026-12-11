package dev.schoenberg.evergore.protocolParser.rest.filter;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ThrottleKeyTest {
	@ParameterizedTest
	@CsvSource({"2001:db8:0:2::1,2001:db8:0:2::b", "2001:db8:0:2::1,2001:db8:0:2:8000::7", "2001:db8::1,2001:db8::b", "2001:db8:0:2:ffff:ffff:ffff:ffff,2001:db8:0:2::"})
	void anIPv6AddressSharesItsKeyWithEveryAddressOfItsNetwork(String first, String second) {
		String firstKey = ThrottleKey.of(first);
		String secondKey = ThrottleKey.of(second);

		assertThat(firstKey).isEqualTo(secondKey);
	}

	@ParameterizedTest
	@CsvSource({"2001:db8:0:2::7,2001:db8:0:3::7", "2001:db8:0:2::7,2001:db9:0:2::7", "2001:db8::1,2001:db8:1::1"})
	void anIPv6AddressHasAnotherKeyThanTheAddressesOfAnotherNetwork(String first, String second) {
		String firstKey = ThrottleKey.of(first);
		String secondKey = ThrottleKey.of(second);

		assertThat(firstKey).isNotEqualTo(secondKey);
	}

	@Test
	void anIPv4AddressHasAnotherKeyThanTheNextAddress() {
		String firstKey = ThrottleKey.of("203.0.113.7");
		String secondKey = ThrottleKey.of("203.0.113.8");

		assertThat(firstKey).isNotEqualTo(secondKey);
	}

	@ParameterizedTest
	@ValueSource(strings = {"203.0.113.7", "::ffff:203.0.113.7", "::ffff:cb00:7107", "not-an-address", "::ffff:cb00:7108"})
	void everyOtherTextIsItsOwnKey(String text) {
		String key = ThrottleKey.of(text);

		assertThat(key).isEqualTo(text);
	}
}
