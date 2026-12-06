package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.helper.config.ReverseProxyConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class ReverseProxyStartupValidatorTest {
	private static final String REFUSAL = "Configuration property 'evergore.reverse-proxy.address' must be one network address, or unset or blank to believe no reverse proxy.";

	private final LoggerSpy logger = new LoggerSpy();

	@ParameterizedTest
	@ValueSource(strings = {"192.0.2.10", "2001:db8::10", "2001:DB8:0:0:0:0:0:10"})
	void oneNetworkAddressAllowsStartup(String address) {
		ReverseProxyStartupValidator tested = validatorWith(Optional.of(address));

		Throwable thrown = catchThrowable(tested::validateReverseProxy);

		assertThat(thrown).isNull();
	}

	@Test
	void anUnsetAddressAllowsStartup() {
		ReverseProxyStartupValidator tested = validatorWith(Optional.empty());

		Throwable thrown = catchThrowable(tested::validateReverseProxy);

		assertThat(thrown).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {"", " ", "   "})
	void aBlankAddressAllowsStartup(String address) {
		ReverseProxyStartupValidator tested = validatorWith(Optional.of(address));

		Throwable thrown = catchThrowable(tested::validateReverseProxy);

		assertThat(thrown).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {"proxy.example", "192.0.2.0/24", "192.0.2.10, 192.0.2.11", "not-an-address", "192.0.2", "256.0.2.10", "192.0.2.10:8080", "192.0.2.010", " 192.0.2.10",
			"192.0.2.10 ", "2001:db8::10%eth0", "[2001:db8::10]"})
	void anythingButOneNetworkAddressCausesStartupFailure(String address) {
		ReverseProxyStartupValidator tested = validatorWith(Optional.of(address));

		Throwable thrown = catchThrowable(tested::validateReverseProxy);

		assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage(REFUSAL);
	}

	@Test
	void theRefusalIsLogged() {
		ReverseProxyStartupValidator tested = validatorWith(Optional.of("proxy.example"));

		Throwable thrown = catchThrowable(tested::validateReverseProxy);

		assertThat(thrown).isInstanceOf(IllegalStateException.class);
		assertThat(logger.errorMessages()).containsExactly(REFUSAL);
	}

	@Test
	void onApplicationEventPropagatesTheFailure() {
		ReverseProxyStartupValidator tested = validatorWith(Optional.of("proxy.example"));

		Throwable thrown = catchThrowable(() -> tested.onApplicationEvent(null));

		assertThat(thrown).isInstanceOf(IllegalStateException.class).hasMessage(REFUSAL);
	}

	private ReverseProxyStartupValidator validatorWith(Optional<String> address) {
		return new ReverseProxyStartupValidator(new ReverseProxyConfiguration(address), logger);
	}
}
