package dev.schoenberg.evergore.protocolParser.acceptance.world;

public class ClientLogin {
	private String name;
	private String value;

	public void remember(String loggedInName, String loginValue) {
		name = loggedInName;
		value = loginValue;
	}

	public String name() {
		return remembered(name);
	}

	public String value() {
		return remembered(value);
	}

	private static String remembered(String held) {
		if (held == null) {
			throw new AssertionError("no client has logged in in this scenario");
		}
		return held;
	}
}
