package dev.schoenberg.evergore.protocolParser.helper.config;

import java.util.Optional;

import io.micronaut.context.annotation.ConfigurationProperties;

@ConfigurationProperties("evergore.reverse-proxy")
public record ReverseProxyConfiguration(Optional<String> address) {}
