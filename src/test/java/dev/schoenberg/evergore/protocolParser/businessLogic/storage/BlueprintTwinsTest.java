package dev.schoenberg.evergore.protocolParser.businessLogic.storage;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType.EINLAGERUNG;
import static dev.schoenberg.evergore.protocolParser.businessLogic.base.TransferType.ENTNAHME;
import static org.assertj.core.api.Assertions.assertThat;

class BlueprintTwinsTest {
	private static final Instant AT = Instant.parse("2026-01-01T11:00:00Z");
	private static final Instant LEGACY_UNTIL = AT.plusSeconds(3600);
	private static final StorageEntry CUT = new StorageEntry(AT, "Aurora", 1, "Kristall-Schwert", 100, ENTNAHME);
	private static final StorageEntry TWIN = new StorageEntry(AT, "Aurora", 1, "Kristall-Schwert (Plan)", 100, ENTNAHME);

	@Test
	void countsARowUnderTheCutNameThatHasNoTwinWhateverTheGameShows() {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(CUT), Function.identity(), List.of(), LEGACY_UNTIL);

		assertThat(counting).containsExactly(CUT);
	}

	@Test
	void countsARowUnderTheCutNameWhileItsTwinIsShown() {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(TWIN, CUT), Function.identity(), List.of(TWIN), LEGACY_UNTIL);

		assertThat(counting).containsExactlyInAnyOrder(TWIN, CUT);
	}

	@Test
	void doesNotCountARowUnderTheCutNameOnceItsTwinIsNoLongerShown() {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(TWIN, CUT), Function.identity(), List.of(), LEGACY_UNTIL);

		assertThat(counting).containsExactly(TWIN);
	}

	@Test
	void alwaysCountsARowUnderTheNameWithThePlan() {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(TWIN), Function.identity(), List.of(), LEGACY_UNTIL);

		assertThat(counting).containsExactly(TWIN);
	}

	@Test
	void pairsTwinsOneToOneSoACutRowWithoutATwinOfItsOwnStillCounts() {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(CUT, CUT, TWIN), Function.identity(), List.of(), LEGACY_UNTIL);

		assertThat(counting).containsExactlyInAnyOrder(CUT, TWIN);
	}

	@Test
	void countsAsManyCutRowsAsTheTwinsStillShown() {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(CUT, CUT, TWIN, TWIN), Function.identity(), List.of(TWIN), LEGACY_UNTIL);

		assertThat(counting).containsExactlyInAnyOrder(CUT, TWIN, TWIN);
	}

	@Test
	void pairsARowUnderTheCutNameOfAMovementAtTheBoundary() {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(TWIN, CUT), Function.identity(), List.of(), AT);

		assertThat(counting).containsExactly(TWIN);
	}

	@Test
	void countsARowUnderTheCutNameOfAMovementAfterTheBoundaryWhateverTheGameShows() {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(TWIN, CUT), Function.identity(), List.of(), AT.minusSeconds(60));

		assertThat(counting).containsExactlyInAnyOrder(TWIN, CUT);
	}

	@Test
	void pairsOnlyTheCutRowsOfMovementsUpToTheBoundaryBesideThoseAfterIt() {
		StorageEntry cutAfter = new StorageEntry(LEGACY_UNTIL.plusSeconds(60), "Aurora", 1, "Kristall-Schwert", 100, ENTNAHME);
		StorageEntry twinAfter = new StorageEntry(LEGACY_UNTIL.plusSeconds(60), "Aurora", 1, "Kristall-Schwert (Plan)", 100, ENTNAHME);

		List<StorageEntry> counting = BlueprintTwins.counting(List.of(TWIN, CUT, twinAfter, cutAfter), Function.identity(), List.of(), LEGACY_UNTIL);

		assertThat(counting).containsExactlyInAnyOrder(TWIN, twinAfter, cutAfter);
	}

	@Test
	void keepsTheRowsInTheOrderTheyWereGiven() {
		StorageEntry other = new StorageEntry(AT, "Boreas", 5, "Eisenbarren", 100, EINLAGERUNG);

		List<StorageEntry> counting = BlueprintTwins.counting(List.of(other, TWIN, CUT), Function.identity(), List.of(TWIN), LEGACY_UNTIL);

		assertThat(counting).containsExactly(other, TWIN, CUT);
	}

	@Test
	void handsBackTheRowsInTheShapeItWasGiven() {
		List<String> labels = BlueprintTwins.counting(List.of("cut", "twin"), label -> label.equals("cut") ? CUT : TWIN, List.of(), LEGACY_UNTIL);

		assertThat(labels).containsExactly("twin");
	}

	@ParameterizedTest(name = "a stored twin that differs in {0} is no twin")
	@MethodSource("twinsThatDiffer")
	void countsARowUnderTheCutNameWhoseStoredPlanRowDiffersInAnyFieldWhateverTheGameShows(String field, StorageEntry differing) {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(CUT, differing), Function.identity(), List.of(), LEGACY_UNTIL);

		assertThat(counting).containsExactlyInAnyOrder(CUT, differing);
	}

	@ParameterizedTest(name = "a shown row that differs in {0} does not show the twin")
	@MethodSource("twinsThatDiffer")
	void doesNotCountARowUnderTheCutNameWhoseTwinTheGameShowsOnlyWithADifferingField(String field, StorageEntry differing) {
		List<StorageEntry> counting = BlueprintTwins.counting(List.of(CUT, TWIN), Function.identity(), List.of(differing), LEGACY_UNTIL);

		assertThat(counting).containsExactly(TWIN);
	}

	static Stream<Arguments> twinsThatDiffer() {
		return Stream
				.of(Arguments.of("the instant", new StorageEntry(AT.plusSeconds(60), "Aurora", 1, "Kristall-Schwert (Plan)", 100, ENTNAHME)),
						Arguments.of("the avatar", new StorageEntry(AT, "Boreas", 1, "Kristall-Schwert (Plan)", 100, ENTNAHME)),
						Arguments.of("the quantity", new StorageEntry(AT, "Aurora", 2, "Kristall-Schwert (Plan)", 100, ENTNAHME)),
						Arguments.of("the quality", new StorageEntry(AT, "Aurora", 1, "Kristall-Schwert (Plan)", 80, ENTNAHME)),
						Arguments.of("the type", new StorageEntry(AT, "Aurora", 1, "Kristall-Schwert (Plan)", 100, EINLAGERUNG)),
						Arguments.of("the item", new StorageEntry(AT, "Aurora", 1, "Onyx-Hose (Plan)", 100, ENTNAHME)));
	}
}
