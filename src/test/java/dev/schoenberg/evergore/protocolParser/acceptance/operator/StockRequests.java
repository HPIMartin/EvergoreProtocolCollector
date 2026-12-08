package dev.schoenberg.evergore.protocolParser.acceptance.operator;

import dev.schoenberg.evergore.protocolParser.acceptance.world.Accounts;
import dev.schoenberg.evergore.protocolParser.acceptance.world.ServiceLog;

public class StockRequests {
	private static final String ADMIN = "admin";

	private final LoginRequests logins;
	private final ServiceLog log;
	private final Accounts accounts;

	public StockRequests(LoginRequests logins, ServiceLog log, Accounts accounts) {
		this.logins = logins;
		this.log = log;
		this.accounts = accounts;
	}

	public Answer asTheOperator(String address) {
		return logins.asking(address, LoginRequests.loginValueIn(logins.logIn(ADMIN, log.adminKeyNamed())));
	}

	public Answer asTheMember(String name, String address) {
		return logins.asking(address, LoginRequests.loginValueIn(logins.logIn(name, accounts.chosenBy(name))));
	}

	public Answer withTheLoginOf(String name, String password, String address) {
		return logins.asking(address, LoginRequests.loginValueIn(logins.logIn(name, password)));
	}
}
