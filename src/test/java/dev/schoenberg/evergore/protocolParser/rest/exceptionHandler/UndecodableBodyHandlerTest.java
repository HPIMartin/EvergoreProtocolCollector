package dev.schoenberg.evergore.protocolParser.rest.exceptionHandler;

import io.micronaut.http.HttpRequest;
import io.netty.handler.codec.compression.DecompressionException;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;

import static org.assertj.core.api.Assertions.assertThat;

class UndecodableBodyHandlerTest {
	private static final String RIGHT_TO_LEFT_OVERRIDE = String.valueOf((char) 0x202e);

	private final LoggerSpy logger = new LoggerSpy();
	private final UndecodableBodyHandler tested = new UndecodableBodyHandler(logger);

	@Test
	void writesThePathOfTheRequestQuotedIntoTheWarning() {
		tested.handle(HttpRequest.POST("/api/v1/login%0D%0AInjected", ""), new DecompressionException("not gzip"));

		assertThat(logger.warnMessages()).containsExactly("Request to \"/api/v1/login%0D%0AInjected\" carried a body its declared encoding does not decode");
	}

	@Test
	void writesAPathThatTurnsTheTextAroundWithThatCharacterEscaped() {
		tested.handle(HttpRequest.POST("/api/v1/lo" + RIGHT_TO_LEFT_OVERRIDE + "gin", ""), new DecompressionException("not gzip"));

		assertThat(logger.warnMessages()).containsExactly("Request to \"/api/v1/lo\\u202egin\" carried a body its declared encoding does not decode");
	}
}
