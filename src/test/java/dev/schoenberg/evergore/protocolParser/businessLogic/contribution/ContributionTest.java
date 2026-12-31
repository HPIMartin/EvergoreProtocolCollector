package dev.schoenberg.evergore.protocolParser.businessLogic.contribution;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.schoenberg.evergore.protocolParser.domain.ExactGold;

import static dev.schoenberg.evergore.protocolParser.domain.ExactGolds.gold;
import static org.assertj.core.api.Assertions.assertThat;

class ContributionTest {
	@ParameterizedTest(name = "{0}")
	@CsvSource({"Alessia, 57938, 0, 45120, 200608, -97550", "Bambor, 58410, 0, 169254, 226494, 1170", "Evildead, 45217, 0, 292118, 239370, 97965",
			"Fugger, 0, 247053, 1171710, 1978211, -1053554", "Aargh, 0, 0, 44208, 44208, 0"})
	void answersTheGuildValueTheSheetWasVerifiedAgainst(String avatar, long bankDeposited, long bankWithdrawn, String storageDeposited, String storageWithdrawn, String expected) {
		Contribution tested = new Contribution(bankDeposited, bankWithdrawn, gold(storageDeposited), gold(storageWithdrawn), Optional.of(GuildShare.NOTHING), Optional.of(0L));

		ExactGold net = tested.net();

		assertThat(net).isEqualTo(gold(expected));
	}

	@Test
	void addsUpTheContributionsOfEveryAvatarIntoTheGuildsOwn() {
		List<Contribution> perAvatar = List
				.of(new Contribution(1500, 200, gold("185.04"), gold("300"), Optional.of(GuildShare.NOTHING), Optional.of(0L)),
						new Contribution(750, 0, gold("46.26"), ExactGold.NOTHING, Optional.of(GuildShare.NOTHING), Optional.of(0L)));

		Contribution total = Contribution.sumOf(perAvatar);

		assertThat(total.bankDeposited()).isEqualTo(2250);
		assertThat(total.bankWithdrawn()).isEqualTo(200);
		assertThat(total.storageDeposited()).isEqualTo(gold("231.3"));
		assertThat(total.storageWithdrawn()).isEqualTo(gold("300"));
	}

	@Test
	void totalsNothingWhileTheGuildHasNoAvatarAtAll() {
		assertThat(Contribution.sumOf(List.of())).isEqualTo(Contribution.NOTHING);
	}

	@Test
	void roundsEachStorageSumToWholeGoldAndLeavesTheBankSumsAlone() {
		WholeGoldContribution tested = new Contribution(1500, 200, gold("185.04"), gold("300.5"), Optional.of(GuildShare.NOTHING), Optional.of(0L)).inWholeGold();

		assertThat(tested)
				.extracting(WholeGoldContribution::bankDeposited, WholeGoldContribution::bankWithdrawn, WholeGoldContribution::storageDeposited,
						WholeGoldContribution::storageWithdrawn)
				.containsExactly(1500L, 200L, 185L, 301L);
	}

	@Test
	void roundsTheNetFromItsExactValueRatherThanFromTheRoundedStorageSums() {
		WholeGoldContribution tested = new Contribution(0, 0, gold("1.26"), gold("0.54"), Optional.of(GuildShare.NOTHING), Optional.of(0L)).inWholeGold();

		assertThat(tested.net()).isEqualTo(1);
	}

	@Test
	void roundsAHalfOfTheNetThatOnlyExactArithmeticKeepsUpToAWholeGold() {
		WholeGoldContribution tested = new Contribution(0, 0, gold("0.7"), gold("0.2"), Optional.of(GuildShare.NOTHING), Optional.of(0L)).inWholeGold();

		assertThat(tested.net()).isEqualTo(1);
	}

	@Test
	void roundsAHalfOfTheFiguresBesideTheGuildsShareThatOnlyExactArithmeticKeepsUpToAWholeGold() {
		WholeGoldContribution tested = new Contribution(0, 0, gold("0.7"), gold("0.2"), Optional.of(GuildShare.NOTHING), Optional.of(0L)).inWholeGold();

		assertThat(tested.guildShare()).map(share -> List.of(share.storageValue(), share.balance())).contains(List.of(1L, 1L));
	}

	@Test
	void roundsANegativeHalfOfTheNetAwayFromZero() {
		WholeGoldContribution tested = new Contribution(0, 0, ExactGold.NOTHING, gold("0.5"), Optional.of(GuildShare.NOTHING), Optional.of(0L)).inWholeGold();

		assertThat(tested.net()).isEqualTo(-1);
	}

	@Test
	void roundsANegativeHalfOfTheFigureBeforeTheGuildsShareAwayFromZero() {
		WholeGoldContribution tested = new Contribution(0, 0, ExactGold.NOTHING, gold("0.5"), Optional.of(GuildShare.NOTHING), Optional.of(0L)).inWholeGold();

		assertThat(tested.guildShare()).map(WholeGoldShare::balance).contains(-1L);
	}

	@Test
	void roundsANegativeHalfOfTheStorageValueAwayFromZero() {
		WholeGoldContribution tested = new Contribution(0, 0, ExactGold.NOTHING, gold("0.5"), Optional.of(GuildShare.NOTHING), Optional.of(0L)).inWholeGold();

		assertThat(tested.guildShare()).map(WholeGoldShare::storageValue).contains(-1L);
	}

	@Test
	void roundsTheFigureBeforeTheGuildsShareFromItsExactValue() {
		WholeGoldContribution tested = new Contribution(0, 0, gold("0.5"), ExactGold.NOTHING, Optional.of(new GuildShare(ExactGold.NOTHING, gold("0.2"))), Optional.of(0L))
				.inWholeGold();

		assertThat(tested.guildShare()).map(WholeGoldShare::balance).contains(0L);
	}

	@Test
	void addsTheDonationToTheFigureBeforeTheGuildsShareBeforeRoundingIt() {
		WholeGoldContribution tested = new Contribution(0, 0, gold("0.3"), ExactGold.NOTHING, Optional.of(new GuildShare(gold("0.4"), ExactGold.NOTHING)), Optional.of(0L))
				.inWholeGold();

		assertThat(tested.guildShare()).map(WholeGoldShare::balance).contains(1L);
	}

	@Test
	void roundsTheStorageValueFromItsExactValueRatherThanFromTheRoundedFlows() {
		WholeGoldContribution tested = new Contribution(0, 0, gold("4.68"), ExactGold.NOTHING, Optional.of(new GuildShare(gold("0.72"), gold("1.2"))), Optional.of(0L))
				.inWholeGold();

		assertThat(tested.guildShare()).map(WholeGoldShare::storageValue).contains(4L);
	}

	@Test
	void answersNoGuildShareWhileNoRecomputeHasProducedOne() {
		Contribution tested = new Contribution(1500, 200, gold("185.04"), gold("300"), Optional.empty(), Optional.of(0L));

		assertThat(tested.guildShare()).isEmpty();
	}

	@Test
	void roundsEachFlowOfTheGuildShareOnItsOwn() {
		WholeGoldContribution tested = new Contribution(0, 0, gold("100.4"), ExactGold.NOTHING, Optional.of(new GuildShare(gold("0.5"), gold("0.4"))), Optional.of(0L))
				.inWholeGold();

		assertThat(tested.guildShare()).map(share -> List.of(share.donation(), share.craftSubsidy())).contains(List.of(1L, 0L));
	}

	@Test
	void totalsNoGuildShareOnceOneAvatarIsMissingHisOwn() {
		List<Contribution> perAvatar = List
				.of(new Contribution(0, 0, gold("10"), ExactGold.NOTHING, Optional.of(new GuildShare(gold("20"), ExactGold.NOTHING)), Optional.of(0L)),
						new Contribution(0, 0, gold("10"), ExactGold.NOTHING, Optional.empty(), Optional.of(0L)));

		Contribution total = Contribution.sumOf(perAvatar);

		assertThat(total.guildShare()).isEmpty();
	}

	@Test
	void totalsAGuildShareOfNothingForAGuildWithoutAnyAvatarRatherThanAnUnknownOne() {
		Contribution total = Contribution.sumOf(List.of());

		assertThat(total.guildShare()).contains(GuildShare.NOTHING);
	}

	@Test
	void tellsAnEmptyGuildApartFromOneWhoseSingleAvatarWasNeverRecomputed() {
		Contribution lonelyAndUnrecomputed = Contribution.sumOf(List.of(new Contribution(0, 0, ExactGold.NOTHING, ExactGold.NOTHING, Optional.empty(), Optional.of(0L))));

		assertThat(lonelyAndUnrecomputed.guildShare()).isEmpty();
	}

	@Test
	void totalsBothFlowsOfEveryAvatarWhileAllOfThemAreKnown() {
		List<Contribution> perAvatar = List
				.of(new Contribution(0, 0, gold("10"), ExactGold.NOTHING, Optional.of(new GuildShare(gold("20"), gold("3"))), Optional.of(0L)),
						new Contribution(0, 0, gold("10"), ExactGold.NOTHING, Optional.of(new GuildShare(gold("30"), gold("4"))), Optional.of(0L)));

		Contribution total = Contribution.sumOf(perAvatar);

		assertThat(total.guildShare()).contains(new GuildShare(gold("50"), gold("7")));
	}
}
