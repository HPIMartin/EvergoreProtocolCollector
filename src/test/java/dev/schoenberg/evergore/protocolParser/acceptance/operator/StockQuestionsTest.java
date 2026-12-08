package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class StockQuestionsTest {
	@ParameterizedTest(name = "{0} is asked at {1}")
	@CsvSource(delimiter = '|', value = {"the guild's newest stock|/api/v1/stock", "the moments of the guild's stock readings|/api/v1/stock/moments"})
	void asksEachQuestionAtItsAddress(String phrase, String address) {
		String asked = StockQuestions.of(phrase);

		assertThat(asked).isEqualTo(address);
	}

	@Test
	void refusesAQuestionNoStepKnows() {
		Throwable refusal = catchThrowable(() -> StockQuestions.of("the guild's oldest stock"));

		assertThat(refusal).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("the guild's oldest stock");
	}

	@ParameterizedTest(name = "the pattern of the steps matches {0}")
	@ValueSource(strings = {"the guild's newest stock", "the moments of the guild's stock readings"})
	void matchesEveryQuestionItAnswersInThePatternOfTheSteps(String phrase) {
		boolean matches = Pattern.matches(StockQuestions.PHRASES, phrase);

		assertThat(matches).isTrue();
	}
}
