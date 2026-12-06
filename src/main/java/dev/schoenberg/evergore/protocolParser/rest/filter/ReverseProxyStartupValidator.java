package dev.schoenberg.evergore.protocolParser.rest.filter;

import java.util.Optional;

import jakarta.inject.Singleton;

import io.micronaut.context.event.ApplicationEventListener;
import io.micronaut.context.event.StartupEvent;

import dev.schoenberg.evergore.protocolParser.Logger;
import dev.schoenberg.evergore.protocolParser.helper.config.ReverseProxyConfiguration;

@Singleton
public class ReverseProxyStartupValidator implements ApplicationEventListener<StartupEvent> {
	private static final String REFUSAL = "Configuration property 'evergore.reverse-proxy.address' must be one network address, or unset or blank to believe no reverse proxy.";

	private final ReverseProxyConfiguration configuration;
	private final Logger logger;

	public ReverseProxyStartupValidator(ReverseProxyConfiguration configuration, Logger logger) {
		this.configuration = configuration;
		this.logger = logger;
	}

	@Override
	public void onApplicationEvent(StartupEvent event) {
		validateReverseProxy();
	}

	void validateReverseProxy() {
		Optional<String> named = configuration.address().filter(address -> !address.isBlank());
		if (named.isPresent() && NetworkAddressText.canonical(named.get()).isEmpty()) {
			logger.error(REFUSAL);
			throw new IllegalStateException(REFUSAL);
		}
	}
}
