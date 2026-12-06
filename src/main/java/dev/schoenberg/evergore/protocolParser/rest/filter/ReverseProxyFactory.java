package dev.schoenberg.evergore.protocolParser.rest.filter;

import jakarta.inject.Singleton;

import io.micronaut.context.annotation.Factory;

import dev.schoenberg.evergore.protocolParser.helper.config.ReverseProxyConfiguration;

@Factory
public class ReverseProxyFactory {
	@Singleton
	ReverseProxy reverseProxy(ReverseProxyConfiguration configuration) {
		return ReverseProxy.from(configuration);
	}
}
