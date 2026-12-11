package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.Optional;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.MutableHttpRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.helper.config.ReverseProxyConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpTest {
	private static final String PROXY = "192.0.2.10";
	private static final String CLIENT = "203.0.113.7";
	private static final String FORWARDED_FOR = "X-Forwarded-For";
	private static final String CONNECTION = "X-Test-Connection";
	private static final ConnectionAddress CONNECTION_IN_HEADER = new ConnectionAddress() {
		@Override
		String of(HttpRequest<?> request) {
			return request.getHeaders().get(CONNECTION);
		}
	};

	@ParameterizedTest
	@CsvSource(delimiter = '|', ignoreLeadingAndTrailingWhitespace = false, value = {"203.0.113.7|203.0.113.7", "203.0.113.8, 203.0.113.7|203.0.113.7",
			"203.0.113.7, 203.0.113.8|203.0.113.8", "not-an-address, 203.0.113.7|203.0.113.7", "2001:db8::8|2001:db8::8", "2001:DB8:0:0:0:0:0:8|2001:db8::8",
			"203.0.113.8,203.0.113.7|203.0.113.7", "203.0.113.8,   203.0.113.7|203.0.113.7", "203.0.113.8,\t203.0.113.7\t|203.0.113.7", "2001:db8::7, 2001:db8::8|2001:db8::8"})
	void aRequestFromTheProxyCountsAtTheLastAddressItNames(String named, String expected) {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_FOR, named);

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(expected);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "not-an-address", "203.0.113.8:443", "[2001:db8::8]:443", "localhost", "203.0.113", "256.0.113.7", "203.0.113.08", "203.0.113.8 INFO forged entry",
			"203.0.113.8, not-an-address", "203.0.113.8,", "203.0.113.8, ", "203.0.113.8,,", "203.0.113.8/32", "203.0.113.8%eth0", "203.0.113.8 203.0.113.7", "99999999999.0.0.1"})
	void aRequestFromTheProxyNamingNoAddressAtTheEndCountsAtTheProxysAddress(String named) {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_FOR, named);

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(PROXY);
	}

	@Test
	void aRequestFromTheProxyNamingNothingCountsAtTheProxysAddress() {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY);

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(PROXY);
	}

	@Test
	void theLastOfTwoHeaderLinesCountsWhereTheProxyAddedItsAddress() {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_FOR, "203.0.113.8").header(FORWARDED_FOR, CLIENT);

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(CLIENT);
	}

	@Test
	void theLastOfTwoHeaderLinesCountsAtItsLastEntry() {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_FOR, "203.0.113.9").header(FORWARDED_FOR, "203.0.113.8, " + CLIENT);

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(CLIENT);
	}

	@Test
	void anEmptyLastHeaderLineCountsAtTheProxysAddress() {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_FOR, CLIENT).header(FORWARDED_FOR, "");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(PROXY);
	}

	@Test
	void aSenderThatIsNotTheProxyCountsAtItsOwnAddressWhateverItClaims() {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(CLIENT).header(FORWARDED_FOR, "203.0.113.8");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(CLIENT);
	}

	@Test
	void aMachineBesideTheProxyCountsAtItsOwnAddressWhateverItClaims() {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom("192.0.2.100").header(FORWARDED_FOR, "203.0.113.8");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo("192.0.2.100");
	}

	@Test
	void aMachineInTheProxysOwnIPv6NetworkIsNotBelievedAndCountsAtItsWholeAddress() {
		ClientIp tested = clientIpBehind("2001:db8::10");
		MutableHttpRequest<?> request = requestFrom("2001:db8::11").header(FORWARDED_FOR, "203.0.113.8");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo("2001:db8::11");
	}

	@ParameterizedTest
	@ValueSource(strings = {"", " ", "   "})
	void withoutANamedProxyEveryRequestCountsAtItsConnectionsAddress(String configured) {
		ClientIp tested = clientIpBehind(configured);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_FOR, "203.0.113.8");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(PROXY);
	}

	@Test
	void withAnUnsetProxyEveryRequestCountsAtItsConnectionsAddress() {
		ClientIp tested = new ClientIp(CONNECTION_IN_HEADER, ReverseProxy.from(new ReverseProxyConfiguration(Optional.empty())));
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_FOR, "203.0.113.8");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(PROXY);
	}

	@Test
	void anAddressThatIsNoNetworkAddressNamesNoProxy() {
		ClientIp tested = clientIpBehind("proxy.example");
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_FOR, "203.0.113.8");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(PROXY);
	}

	@Test
	void anIPv6ProxyIsRecognisedByTheJavaWrittenFormOfItsAddress() {
		ClientIp tested = clientIpBehind("2001:db8::10");
		MutableHttpRequest<?> request = requestFrom("2001:db8:0:0:0:0:0:10").header(FORWARDED_FOR, CLIENT);

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(CLIENT);
	}

	@Test
	void anIPv6ProxyNamingNothingCountsAtItsCanonicalAddress() {
		ClientIp tested = clientIpBehind("2001:DB8::10");
		MutableHttpRequest<?> request = requestFrom("2001:db8:0:0:0:0:0:10");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo("2001:db8::10");
	}

	@ParameterizedTest
	@ValueSource(strings = {"2001:db8:0:0:0:0:0:7", PROXY})
	void oneIPv6MemberCountsInOneSpellingDirectOrThroughTheProxy(String connection) {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(connection).header(FORWARDED_FOR, "2001:db8::7");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo("2001:db8::7");
	}

	@Test
	void withoutANamedProxyAnIPv6ConnectionCountsAtItsCanonicalAddress() {
		ClientIp tested = clientIpBehind("");
		MutableHttpRequest<?> request = requestFrom("2001:DB8:0:0:0:0:0:7");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo("2001:db8::7");
	}

	@Test
	void theForwardedAndRealIpHeadersAreNeverRead() {
		ClientIp tested = clientIpBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header("Forwarded", "for=203.0.113.8").header("X-Real-IP", "203.0.113.9");

		String counted = tested.of(request);

		assertThat(counted).isEqualTo(PROXY);
	}

	private ClientIp clientIpBehind(String proxy) {
		return new ClientIp(CONNECTION_IN_HEADER, ReverseProxy.from(new ReverseProxyConfiguration(Optional.of(proxy))));
	}

	private MutableHttpRequest<?> requestFrom(String connection) {
		return HttpRequest.GET("/").header(CONNECTION, connection);
	}
}
