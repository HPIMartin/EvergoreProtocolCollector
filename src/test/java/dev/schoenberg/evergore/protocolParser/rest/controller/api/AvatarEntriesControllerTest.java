package dev.schoenberg.evergore.protocolParser.rest.controller.api;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.schoenberg.evergore.protocolParser.LoggerSpy;
import dev.schoenberg.evergore.protocolParser.businessLogic.banking.BankRepositoryStub;
import dev.schoenberg.evergore.protocolParser.businessLogic.storage.StorageRepositoryStub;
import dev.schoenberg.evergore.protocolParser.exceptions.NoElementFound;
import dev.schoenberg.evergore.protocolParser.rest.controller.api.wire.TransferTypeWireNames;

import static dev.schoenberg.evergore.protocolParser.rest.controller.api.PageRequest.DEFAULT_SIZE;
import static dev.schoenberg.evergore.protocolParser.rest.controller.api.SortRequest.DEFAULT_DIRECTION;
import static dev.schoenberg.evergore.protocolParser.rest.controller.api.SortRequest.DEFAULT_SORT;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class AvatarEntriesControllerTest {
	private static final String RIGHT_TO_LEFT_OVERRIDE = String.valueOf((char) 0x202e);
	private static final int FIRST_PAGE = 0;
	private static final int WHOLE_PAGE = Integer.parseInt(DEFAULT_SIZE);

	private final LoggerSpy logger = new LoggerSpy();
	private final AvatarEntriesController tested = new AvatarEntriesController(new BankRepositoryStub(), new StorageRepositoryStub(), new TransferTypeWireNames(), logger);

	static Stream<Arguments> avatarsWithTheLineLoggedForThem() {
		return Stream
				.of(Arguments.of("Aurora", "Looking for entries for \"Aurora\""),
						Arguments.of("Aurora\nINFO forged line", "Looking for entries for \"Aurora\\u000aINFO forged line\""),
						Arguments.of("Aurora\r\nINFO forged line", "Looking for entries for \"Aurora\\u000d\\u000aINFO forged line\""),
						Arguments.of("Au\\u000arora", "Looking for entries for \"Au\\\\u000arora\""), Arguments.of("Au\"rora", "Looking for entries for \"Au\\\"rora\""),
						Arguments.of("Au" + RIGHT_TO_LEFT_OVERRIDE + "rora", "Looking for entries for \"Au\\u202erora\""));
	}

	@ParameterizedTest
	@MethodSource("avatarsWithTheLineLoggedForThem")
	void writesTheAvatarOfABankLedgerRequestQuotedAndEscapedIntoTheLine(String avatar, String line) {
		Throwable refused = catchThrowable(() -> tested.bankEntries(avatar, FIRST_PAGE, WHOLE_PAGE, DEFAULT_SORT, DEFAULT_DIRECTION));

		assertThat(refused).isInstanceOf(NoElementFound.class);
		List<String> logged = logger.infoMessages();
		assertThat(logged).containsExactly(line);
	}

	@ParameterizedTest
	@MethodSource("avatarsWithTheLineLoggedForThem")
	void writesTheAvatarOfAStorageLedgerRequestQuotedAndEscapedIntoTheLine(String avatar, String line) {
		Throwable refused = catchThrowable(() -> tested.storageEntries(avatar, FIRST_PAGE, WHOLE_PAGE, DEFAULT_SORT, DEFAULT_DIRECTION));

		assertThat(refused).isInstanceOf(NoElementFound.class);
		List<String> logged = logger.infoMessages();
		assertThat(logged).containsExactly(line);
	}
}
