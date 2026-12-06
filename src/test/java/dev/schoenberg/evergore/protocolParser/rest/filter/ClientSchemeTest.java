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

class ClientSchemeTest {
	private static final String PROXY = "192.0.2.10";
	private static final String CLIENT = "203.0.113.7";
	private static final String FORWARDED_PROTO = "X-Forwarded-Proto";
	private static final String CONNECTION = "X-Test-Connection";
	private static final ConnectionAddress CONNECTION_IN_HEADER = new ConnectionAddress() {
		@Override
		String of(HttpRequest<?> request) {
			return request.getHeaders().get(CONNECTION);
		}
	};

	@ParameterizedTest
	@ValueSource(strings = {"https", "HTTPS", "Https", "http, https", "http,https", "http,   https", "http,\thttps\t", "https, https"})
	void aRequestFromTheProxyReportingHttpsAtTheEndCameOverHttps(String reported) {
		ClientScheme tested = schemeBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_PROTO, reported);

		boolean https = tested.isHttps(request);

		assertThat(https).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {"http", "HTTP", "", "ftp", "https, http", "https,", "https, ", "https x", "https;http", "httpss", "ttps", "wss"})
	void aRequestFromTheProxyNotReportingHttpsAtTheEndDidNotComeOverHttps(String reported) {
		ClientScheme tested = schemeBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_PROTO, reported);

		boolean https = tested.isHttps(request);

		assertThat(https).isFalse();
	}

	@Test
	void aRequestFromTheProxyReportingNothingDidNotComeOverHttps() {
		ClientScheme tested = schemeBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY);

		boolean https = tested.isHttps(request);

		assertThat(https).isFalse();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {"http|https|true", "https|http|false", "http, https|http|false", "https, http|https|true", "https|http, https|true",
			"http|https, http|false", "https|''|false"})
	void ofTwoHeaderLinesTheLastEntryOfTheLastLineDecides(String first, String last, boolean expected) {
		ClientScheme tested = schemeBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_PROTO, first).header(FORWARDED_PROTO, last);

		boolean https = tested.isHttps(request);

		assertThat(https).isEqualTo(expected);
	}

	@Test
	void aSenderThatIsNotTheProxyClaimingHttpsDidNotComeOverHttps() {
		ClientScheme tested = schemeBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(CLIENT).header(FORWARDED_PROTO, "https");

		boolean https = tested.isHttps(request);

		assertThat(https).isFalse();
	}

	@Test
	void aMachineBesideTheProxyClaimingHttpsDidNotComeOverHttps() {
		ClientScheme tested = schemeBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom("192.0.2.100").header(FORWARDED_PROTO, "https");

		boolean https = tested.isHttps(request);

		assertThat(https).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {"", " ", "   ", "proxy.example", "192.0.2.010", "192.0.2.10:443"})
	void withoutANamedProxyNoRequestCameOverHttps(String configured) {
		ClientScheme tested = schemeBehind(configured);
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_PROTO, "https");

		boolean https = tested.isHttps(request);

		assertThat(https).isFalse();
	}

	@Test
	void withAnUnsetProxyNoRequestCameOverHttps() {
		ClientScheme tested = new ClientScheme(CONNECTION_IN_HEADER, ReverseProxy.from(new ReverseProxyConfiguration(Optional.empty())));
		MutableHttpRequest<?> request = requestFrom(PROXY).header(FORWARDED_PROTO, "https");

		boolean https = tested.isHttps(request);

		assertThat(https).isFalse();
	}

	@Test
	void anIPv6ProxyIsRecognisedByTheJavaWrittenFormOfItsAddress() {
		ClientScheme tested = schemeBehind("2001:DB8::10");
		MutableHttpRequest<?> request = requestFrom("2001:db8:0:0:0:0:0:10").header(FORWARDED_PROTO, "https");

		boolean https = tested.isHttps(request);

		assertThat(https).isTrue();
	}

	@Test
	void theForwardedHeaderIsNeverRead() {
		ClientScheme tested = schemeBehind(PROXY);
		MutableHttpRequest<?> request = requestFrom(PROXY).header("Forwarded", "proto=https").header("X-Forwarded-Ssl", "on").header("Front-End-Https", "on");

		boolean https = tested.isHttps(request);

		assertThat(https).isFalse();
	}

	private ClientScheme schemeBehind(String proxy) {
		return new ClientScheme(CONNECTION_IN_HEADER, ReverseProxy.from(new ReverseProxyConfiguration(Optional.of(proxy))));
	}

	private MutableHttpRequest<?> requestFrom(String connection) {
		return HttpRequest.GET("/").header(CONNECTION, connection);
	}
}
