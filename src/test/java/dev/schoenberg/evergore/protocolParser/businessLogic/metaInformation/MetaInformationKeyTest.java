package dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation;

import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.schoenberg.evergore.protocolParser.domain.ExactGold;

import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankPlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getBankWithdrawal;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getHuntDays;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageCraftSubsidy;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageDonation;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStoragePlacement;
import static dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey.getStorageWithdrawal;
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

	@Test
	void namesTheSixSumsOfOneAvatar() {
		List<String> ids = Stream
				.of(getBankPlacement(AVATAR), getBankWithdrawal(AVATAR), getStoragePlacement(AVATAR), getStorageWithdrawal(AVATAR), getStorageDonation(AVATAR),
						getStorageCraftSubsidy(AVATAR))
				.map(key -> key.id)
				.toList();

		assertThat(ids)
				.containsExactly("bank_placement_Aurora", "bank_withdrawal_Aurora", "storage_placement_Aurora", "storage_withdrawal_Aurora", "storage_donation_Aurora",
						"storage_craft_subsidy_Aurora");
	}

	@Test
	void namesTheHuntDaysOfOneAvatar() {
		MetaInformationKey<Long> huntDays = getHuntDays(AVATAR);

		assertThat(huntDays.id).isEqualTo("hunt_days_Aurora");
	}

	@Test
	void storesAStorageSumAsItsThousandths() {
		String stored = getStoragePlacement(AVATAR).serialize(gold("9889929.6"));

		assertThat(stored).isEqualTo("9889929600");
	}

	@Test
	void readsAStorageSumBackFromItsThousandths() {
		ExactGold sum = getStoragePlacement(AVATAR).deserialize("9889929600");

		assertThat(sum).isEqualTo(gold("9889929.6"));
	}

	@ParameterizedTest
	@ValueSource(strings = {"4.2", "NaN", "Infinity"})
	void refusesAStoredStorageSumThatIsNoWholeNumberOfThousandths(String raw) {
		Throwable refusal = catchThrowable(() -> getStoragePlacement(AVATAR).deserialize(raw));

		assertThat(refusal).isInstanceOf(NumberFormatException.class);
	}
}
