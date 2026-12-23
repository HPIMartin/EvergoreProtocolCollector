package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.time.Instant;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class StockQuestionsTest {
	private static final Instant START_OF_THAT_COLLECTION = Instant.parse("2026-01-02T04:00:00Z");

	@ParameterizedTest(name = "{0} is asked at {1}")
	@CsvSource(delimiter = '|', value = {"the guild's newest stock|/api/v1/stock", "the moments of the guild's stock readings|/api/v1/stock/moments",
			"the guild's stock read at 02.01.2026 05:00|/api/v1/stock?at=2026-01-02T04:00:00Z", "the guild's stock read at 15.07.2026 13:00|/api/v1/stock?at=2026-07-15T11:00:00Z",
			"the guild's stock read at \"gestern\"|/api/v1/stock?at=gestern", "the guild's stock read at \"2026-01-02 04:00\"|/api/v1/stock?at=2026-01-02+04%3A00",
			"the guild's stock read one minute after the start of that collection|/api/v1/stock?at=2026-01-02T04:01:00Z"})
	void asksEachQuestionAtItsAddress(String phrase, String address) {
		String asked = StockQuestions.of(phrase, () -> START_OF_THAT_COLLECTION);

		assertThat(asked).isEqualTo(address);
	}

	@ParameterizedTest(name = "{0} is asked at {1}")
	@CsvSource(delimiter = '|', value = {"the course of \"Unobtainium\" in the guild's stock|/api/v1/stock/course?item=Unobtainium",
			"the course of \"Kurzschwert (Plan)\" in the guild's stock|/api/v1/stock/course?item=Kurzschwert+%28Plan%29",
			"the course of \"Käse\" in the guild's stock|/api/v1/stock/course?item=K%C3%A4se"})
	void asksTheCourseOfAnItemAtItsAddressWithTheNameEncoded(String phrase, String address) {
		String asked = StockQuestions.of(phrase, () -> START_OF_THAT_COLLECTION);

		assertThat(asked).isEqualTo(address);
	}

	@ParameterizedTest(name = "the pattern of the steps matches {0}")
	@ValueSource(strings = {"the course of \"Unobtainium\" in the guild's stock", "the course of \"Kurzschwert (Plan)\" in the guild's stock"})
	void matchesTheQuestionForTheCourseOfAnItemInThePatternOfTheSteps(String phrase) {
		boolean matches = Pattern.matches(StockQuestions.PHRASES, phrase);

		assertThat(matches).isTrue();
	}

	@Test
	void asksForTheStartOfNoCollectionWhereAQuestionNamesNone() {
		String asked = StockQuestions.of("the guild's newest stock", () -> {
			throw new AssertionError("no collection was named");
		});

		assertThat(asked).isEqualTo("/api/v1/stock");
	}

	@Test
	void refusesAQuestionNoStepKnows() {
		Throwable refusal = catchThrowable(() -> StockQuestions.of("the guild's oldest stock", () -> START_OF_THAT_COLLECTION));

		assertThat(refusal).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("the guild's oldest stock");
	}

	@ParameterizedTest(name = "the pattern of the steps matches {0}")
	@ValueSource(strings = {"the guild's newest stock", "the moments of the guild's stock readings", "the guild's stock read at 02.01.2026 05:00",
			"the guild's stock read at \"gestern\"", "the guild's stock read one minute after the start of that collection"})
	void matchesEveryQuestionItAnswersInThePatternOfTheSteps(String phrase) {
		boolean matches = Pattern.matches(StockQuestions.PHRASES, phrase);

		assertThat(matches).isTrue();
	}
}
