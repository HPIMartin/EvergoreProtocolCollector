package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.LoginSource;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Role;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageRecord;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class UsageNoticeTest {
	private static final Instant NOW = Instant.parse("2026-11-27T10:15:00Z");

	private final CannedUsageReader reader = new CannedUsageReader();
	private final RecordingUsageRecords repository = new RecordingUsageRecords();
	private final UsageNotice tested = new UsageNotice(reader, repository, Clock.fixed(NOW, ZoneOffset.UTC));

	@Test
	void keepsTheAnswerOfAMemberUnderTheFoldedNameOfTheLoginAtTheMomentOfTheClockInOneWrite() {
		boolean kept = tested.answer(memberLogin("Ärger"));

		assertThat(kept).isTrue();
		assertThat(repository.batches()).containsExactly(List.of(new UsageRecord("ärger", NOW, UsageKind.NOTICE_UNDERSTOOD, Optional.empty())));
	}

	@Test
	void keepsNoSecondAnswerOfAnAccountThatHasAnsweredAlreadyAndAnswersAlike() {
		reader.answered("aurora");

		boolean kept = tested.answer(memberLogin("Aurora"));

		assertThat(kept).isTrue();
		assertThat(repository.records()).isEmpty();
	}

	@Test
	void letsAFailedWriteFailTheAnswerSoThatNoMemberIsToldItWasKept() {
		repository.failTheFirstBatch();

		Throwable failure = catchThrowable(() -> tested.answer(memberLogin("Aurora")));

		assertThat(failure).isSameAs(RecordingUsageRecords.FAILURE);
	}

	@Test
	void refusesTheAnswerOfTheAdminKeyAndKeepsNothing() {
		Login admin = new Login("admin", Role.ADMIN, 0, LoginSource.ADMIN_KEY, "id", NOW, NOW.plus(Login.LIFETIME));

		boolean kept = tested.answer(admin);

		assertThat(kept).isFalse();
		assertThat(repository.records()).isEmpty();
	}

	@ParameterizedTest
	@CsvSource({"ACCOUNT,false,true", "ACCOUNT,true,false", "ADMIN_KEY,false,false"})
	void standsForAnAccountThatHasNotAnsweredAndForNoOneElse(LoginSource source, boolean answered, boolean expected) {
		if (answered) {
			reader.answered("aurora");
		}

		boolean stands = tested.stands(new Login("Aurora", Role.MEMBER, 0, source, "id", NOW, NOW.plus(Login.LIFETIME)));

		assertThat(stands).isEqualTo(expected);
	}

	private static Login memberLogin(String name) {
		return new Login(name, Role.MEMBER, 0, LoginSource.ACCOUNT, "id", NOW, NOW.plus(Login.LIFETIME));
	}
}
