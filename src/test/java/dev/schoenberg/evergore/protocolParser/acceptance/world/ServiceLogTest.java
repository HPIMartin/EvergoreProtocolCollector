package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceLogTest {
	private static final String ANNOUNCEMENT = "Console admin key, valid until the next restart: ";

	private final ServiceLog tested = new ServiceLog();

	@Test
	void namesTheAdminKeyTheServiceAnnounced() {
		tested.write("Starting");
		tested.write(ANNOUNCEMENT + "first-key");

		String key = tested.adminKeyNamed();

		assertThat(key).isEqualTo("first-key");
	}

	@Test
	void namesTheKeyOfTheLatestStartWhenTheServiceWasStartedMoreThanOnce() {
		tested.write(ANNOUNCEMENT + "first-key");
		tested.write("Scheduled extraction finished!");
		tested.write(ANNOUNCEMENT + "second-key");

		String key = tested.adminKeyNamed();

		assertThat(key).isEqualTo("second-key");
	}

	static Stream<String> lineTerminators() {
		return Stream.of("\r\n", "\n", "\r", String.valueOf((char) 0x85), String.valueOf((char) 0x2028), String.valueOf((char) 0x2029));
	}

	@ParameterizedTest
	@MethodSource("lineTerminators")
	void showsAMessageWithALineTerminatorAsTwoLinesAsAnOperatorsReaderDoes(String terminator) {
		tested.write("Looking for entries for Aurora" + terminator + "INFO forged line");

		List<String> lines = tested.lines();

		assertThat(lines).containsExactly("Looking for entries for Aurora", "INFO forged line");
	}

	@Test
	void failsWhenTheServiceNamedNoKey() {
		tested.write("Starting");

		assertThatThrownBy(tested::adminKeyNamed).isInstanceOf(AssertionError.class);
	}
}
