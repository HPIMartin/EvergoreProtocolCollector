package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.schoenberg.evergore.protocolParser.businessLogic.account.Account;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.LoginSource;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.PasswordState;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Role;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageRecord;

import static org.assertj.core.api.Assertions.assertThat;

class UsageReportsTest {
	private static final Instant NOW = Instant.parse("2026-11-27T10:15:00Z");

	private final InMemoryAccounts accounts = new InMemoryAccounts(new ArrayList<>());
	private final RecordedUsage usage = new RecordedUsage();
	private final UsageReports tested = new UsageReports(accounts, usage, Clock.fixed(NOW, ZoneOffset.UTC));

	@Test
	void recordsAReadableReportUnderTheFoldedNameOfTheLoginAtTheMomentOfTheClock() {
		boolean taken = tested.take(memberLogin("Ärger"), Map.of("view", "overview"));

		assertThat(taken).isTrue();
		assertThat(usage.records()).containsExactly(new UsageRecord("ärger", NOW, UsageKind.VIEW_OVERVIEW, Optional.empty()));
	}

	@Test
	void recordsAnOptionWithItsDetail() {
		boolean taken = tested.take(memberLogin("Aurora"), Map.of("option", "lastColumn", "figure", "balance"));

		assertThat(taken).isTrue();
		assertThat(usage.records()).containsExactly(new UsageRecord("aurora", NOW, UsageKind.LAST_COLUMN_SWITCH, Optional.of("balance")));
	}

	@ParameterizedTest
	@CsvSource({"bank,VIEW_BANK", "storage,VIEW_STORAGE"})
	void keepsTheSpellingOfTheAccountForAReportedLedger(String ledger, UsageKind kind) {
		holdAccount("Älfrida");

		tested.take(memberLogin("Aurora"), Map.of("view", ledger, "avatar", " ÄLFRIDA "));

		assertThat(usage.records()).containsExactly(new UsageRecord("aurora", NOW, kind, Optional.of("Älfrida")));
	}

	@ParameterizedTest
	@CsvSource({"bank,VIEW_BANK", "storage,VIEW_STORAGE"})
	void keepsNothingOfANameWithoutAnAccountForAReportedLedger(String ledger, UsageKind kind) {
		holdAccount("Aurora");

		boolean taken = tested.take(memberLogin("Aurora"), Map.of("view", ledger, "avatar", "Fremder"));

		assertThat(taken).isTrue();
		assertThat(usage.records()).containsExactly(new UsageRecord("aurora", NOW, kind, Optional.empty()));
	}

	@Test
	void recordsAReportOfTheAdminKeyUnderAdmin() {
		Login admin = new Login("admin", Role.ADMIN, 0, LoginSource.ADMIN_KEY, "id", NOW, NOW.plus(Login.LIFETIME));

		tested.take(admin, Map.of("view", "admin"));

		assertThat(usage.records()).containsExactly(new UsageRecord("admin", NOW, UsageKind.VIEW_ADMIN, Optional.empty()));
	}

	@Test
	void recordsNothingOfAReportThePageNeverSends() {
		boolean taken = tested.take(memberLogin("Aurora"), Map.of("view", "kalender"));

		assertThat(taken).isFalse();
		assertThat(usage.records()).isEmpty();
	}

	private void holdAccount(String avatar) {
		accounts.hold(new Account(avatar, "hash", PasswordState.CHOSEN, Role.MEMBER, Optional.empty()));
	}

	private static Login memberLogin(String name) {
		return new Login(name, Role.MEMBER, 0, LoginSource.ACCOUNT, "id", NOW, NOW.plus(Login.LIFETIME));
	}
}
