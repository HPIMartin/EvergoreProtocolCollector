package dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.domain.ExactGold;

import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStoragePlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getSumsRecomputedAt;
import static dev.schoenberg.evergore.protocolParser.domain.ExactGolds.gold;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class MetaInformationKeyTest {

	private static final String AVATAR = "Aurora";
	private static final Instant BERLIN_FALL_BACK_FIRST_PASS = Instant.parse("2026-10-25T00:30:00Z");
	private static final Instant BERLIN_FALL_BACK_SECOND_PASS = Instant.parse("2026-10-25T01:30:00Z");

	private final MetaInformationKey<Instant> tested = getSumsRecomputedAt(AVATAR);

	@Test
	void namesTheRecomputeInstantOfOneAvatar() {
		assertThat(tested.id).isEqualTo("sums_recomputed_at_" + AVATAR);
	}

	@Test
	void serializesARecomputeInstantAsEpochMillis() {
		assertThat(tested.serialize(Instant.parse("2026-09-09T03:12:00Z"))).isEqualTo("1788923520000");
	}

	@Test
	void readsARecomputeInstantBackFromEpochMillis() {
		assertThat(tested.deserialize("1788923520000")).isEqualTo(Instant.parse("2026-09-09T03:12:00Z"));
	}

	@Test
	void keepsBothHoursOfTheBerlinFallBackApart() {
		String firstPass = tested.serialize(BERLIN_FALL_BACK_FIRST_PASS);
		String secondPass = tested.serialize(BERLIN_FALL_BACK_SECOND_PASS);

		assertThat(firstPass).isNotEqualTo(secondPass);
		assertThat(tested.deserialize(firstPass)).isEqualTo(BERLIN_FALL_BACK_FIRST_PASS);
		assertThat(tested.deserialize(secondPass)).isEqualTo(BERLIN_FALL_BACK_SECOND_PASS);
	}

	@Test
	void readsBackEveryRecomputeInstantItWrote() {
		Instant recomputed = Instant.parse("2026-03-29T00:30:00Z");

		assertThat(tested.deserialize(tested.serialize(recomputed))).isEqualTo(recomputed);
	}

	@ParameterizedTest
	@ValueSource(strings = {"9889929.600000001", "9889929.5996"})
	void readsAStoredSumAsTheNearestThousandthOfAGold(String raw) {
		ExactGold stored = getStoragePlacement(AVATAR).deserialize(raw);

		assertThat(stored).isEqualTo(gold("9889929.6"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"NaN", "Infinity", "-Infinity"})
	void refusesAStoredSumThatIsNoFiniteNumber(String raw) {
		Throwable refusal = catchThrowable(() -> getStoragePlacement(AVATAR).deserialize(raw));

		assertThat(refusal).isInstanceOf(NumberFormatException.class);
	}
}
