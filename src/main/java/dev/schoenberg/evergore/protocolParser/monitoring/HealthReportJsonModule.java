package dev.schoenberg.evergore.protocolParser.monitoring;

import jakarta.inject.Singleton;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.micronaut.context.annotation.Factory;
import io.micronaut.management.health.indicator.HealthResult;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.module.SimpleModule;

@Factory
public class HealthReportJsonModule {
	@Singleton
	JacksonModule healthReportWithoutUnknownParts() {
		return new SimpleModule().setMixInAnnotation(HealthResult.class, OnlyWhatIsKnown.class);
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	@JsonPropertyOrder({"status", "details", "name"})
	abstract static class OnlyWhatIsKnown {}
}
