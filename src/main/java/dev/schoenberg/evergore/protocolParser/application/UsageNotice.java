package dev.schoenberg.evergore.protocolParser.application;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import dev.schoenberg.evergore.protocolParser.businessLogic.account.Login;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.LoginName;
import dev.schoenberg.evergore.protocolParser.businessLogic.account.LoginSource;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageKind;
import dev.schoenberg.evergore.protocolParser.businessLogic.usage.UsageRecord;

public class UsageNotice {
	private final UsageRecordReader reader;
	private final UsageRecordRepository repository;
	private final Clock clock;

	public UsageNotice(UsageRecordReader reader, UsageRecordRepository repository, Clock clock) {
		this.reader = reader;
		this.repository = repository;
		this.clock = clock;
	}

	public boolean stands(Login login) {
		return login.source() == LoginSource.ACCOUNT && !reader.hasAnsweredTheNotice(accountKeyOf(login));
	}

	public boolean answer(Login login) {
		if (login.source() == LoginSource.ADMIN_KEY) {
			return false;
		}
		String accountKey = accountKeyOf(login);
		if (!reader.hasAnsweredTheNotice(accountKey)) {
			repository.addAll(List.of(new UsageRecord(accountKey, clock.instant(), UsageKind.NOTICE_UNDERSTOOD, Optional.empty())));
		}
		return true;
	}

	private static String accountKeyOf(Login login) {
		return new LoginName(login.accountName()).key();
	}
}
