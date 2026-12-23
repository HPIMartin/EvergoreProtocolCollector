package dev.schoenberg.evergore.protocolParser.helper.selenium;

import dev.schoenberg.evergore.protocolParser.helper.config.Configuration;

public final class ServiceBrowserStart {
	private ServiceBrowserStart() {}

	public static void main(String[] args) {
		Configuration config = new Configuration();
		Browser.fromString(config.browser).getDriver(config).quit();
	}
}
