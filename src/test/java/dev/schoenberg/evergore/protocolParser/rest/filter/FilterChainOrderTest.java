package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.application.LogOut;
import dev.schoenberg.evergore.protocolParser.application.LoginGenerations;
import dev.schoenberg.evergore.protocolParser.application.RecordedUsage;
import dev.schoenberg.evergore.protocolParser.application.ValidLogins;
import dev.schoenberg.evergore.protocolParser.helper.config.RateLimitConfiguration;
import dev.schoenberg.evergore.protocolParser.helper.config.ReverseProxyConfiguration;
import dev.schoenberg.evergore.protocolParser.helper.config.SecurityConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

class FilterChainOrderTest {
	private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
	private static final Duration INTERVAL = Duration.ofSeconds(10);
	private static final Duration BLOCK_DURATION = Duration.ofMinutes(1);
	private static final long ONE_REQUEST_PER_INTERVAL = 1;
	private static final int ONE_CLIENT = 1;
	private static final int ONE_REQUEST_AT_ONCE = 1;

	private final ClientIp clientIp = new ClientIp(new ConnectionAddress(), ReverseProxy.from(new ReverseProxyConfiguration(Optional.empty())));
	private final LoggerSpy logger = new LoggerSpy();
	private final PathCanonicalizer canonicalizer = new PathCanonicalizer();

	@Test
	void logsThenReadsTheLoginThenThrottlesThenAnswersAnUnreadableRequestThenChecksTheAccessThenLimitsTheLoginBodyThenRecordsAPageLoad() {
		List<Integer> orders = List
				.of(auditLogFilter().getOrder(), loginReadingFilter().getOrder(), rateLimitFilter().getOrder(), new UnreadableRequestFilter().getOrder(), accessFilter().getOrder(),
						new LoginBodyLimitFilter(canonicalizer).getOrder(), pageLoadRecordingFilter().getOrder());

		assertThat(orders).containsExactly(1, 2, 3, 4, 5, 6, 7);
	}

	private PageLoadRecordingFilter pageLoadRecordingFilter() {
		return new PageLoadRecordingFilter(new SpaNavigations(canonicalizer, new SpaNavigationPaths()), new RecordedUsage(), Clock.systemUTC());
	}

	private RequestAuditLogFilter auditLogFilter() {
		return new RequestAuditLogFilter(clientIp, logger);
	}

	private LoginReadingFilter loginReadingFilter() {
		return new LoginReadingFilter(new ValidLogins(new NoSignedLogins(), new LoginGenerations(), new LogOut(Clock.systemUTC(), new RecordedUsage())));
	}

	private RateLimitFilter rateLimitFilter() {
		RateLimitConfiguration configuration = new RateLimitConfiguration(ONE_REQUEST_PER_INTERVAL, INTERVAL, BLOCK_DURATION, ONE_CLIENT, ONE_REQUEST_AT_ONCE, INTERVAL);
		MutableClock clock = new MutableClock(START);

		return new RateLimitFilter(new LoginPots(configuration, clock, logger), new AnonymousBuckets(configuration, clock), clientIp, new PathCanonicalizer());
	}

	private AccessFilter accessFilter() {
		SecurityConfiguration configuration = new SecurityConfiguration(List.of());

		return new AccessFilter(canonicalizer, new PublicPaths(configuration), new SpaNavigations(canonicalizer, new SpaNavigationPaths()), logger);
	}
}
