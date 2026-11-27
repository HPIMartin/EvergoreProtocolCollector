package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.util.Map;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.account.Account;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.LoginName;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.ReportedUse;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageRecord;

public class UsageReports {
	private final AccountRepository accounts;
	private final UsageRecording usage;
	private final Clock clock;

	public UsageReports(AccountRepository accounts, UsageRecording usage, Clock clock) {
		this.accounts = accounts;
		this.usage = usage;
		this.clock = clock;
	}

	public boolean take(Login login, Map<String, String> sent) {
		Optional<ReportedUse> read = ReportedUse.read(sent);
		read.ifPresent(use -> usage.record(new UsageRecord(new LoginName(login.accountName()).key(), clock.instant(), use.kind(), detailOf(use))));
		return read.isPresent();
	}

	private Optional<String> detailOf(ReportedUse use) {
		if (use.kind() == UsageKind.VIEW_BANK || use.kind() == UsageKind.VIEW_STORAGE) {
			return use.detail().flatMap(name -> accounts.findByNameKey(new LoginName(name).key())).map(Account::avatar);
		}
		return use.detail();
	}
}
