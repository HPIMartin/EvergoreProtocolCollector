package dev.schoenberg.evergore.protocolParser.rest.exceptionHandler;

import io.micronaut.http.HttpRequest;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.server.exceptions.response.ErrorContext;
import org.junit.jupiter.api.Test;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;

import static org.assertj.core.api.Assertions.assertThat;

class BareErrorResponseProcessorTest {
	private static final String RIGHT_TO_LEFT_OVERRIDE = String.valueOf((char) 0x202e);

	private final LoggerSpy logger = new LoggerSpy();
	private final BareErrorResponseProcessor tested = new BareErrorResponseProcessor(logger);

	@Test
	void writesThePathOfARequestAnsweredWithAServerErrorQuotedIntoTheErrorLine() {
		ErrorContext failed = ErrorContext.builder(HttpRequest.GET("/api/v1/avatars/Aurora%0D%0AInjected/bank")).build();

		tested.processResponse(failed, HttpResponse.status(HttpStatus.INTERNAL_SERVER_ERROR));

		assertThat(logger.errorMessages()).containsExactly("Request to \"/api/v1/avatars/Aurora%0D%0AInjected/bank\" answered 500");
	}

	@Test
	void writesAPathThatTurnsTheTextAroundWithThatCharacterEscapedIntoTheWarningOfABadRequest() {
		ErrorContext failed = ErrorContext.builder(HttpRequest.GET("/api/v1/avatars/Au" + RIGHT_TO_LEFT_OVERRIDE + "rora/bank")).build();

		tested.processResponse(failed, HttpResponse.status(HttpStatus.BAD_REQUEST));

		assertThat(logger.warnMessages()).containsExactly("Request to \"/api/v1/avatars/Au\\u202erora/bank\" answered 400");
	}
}
