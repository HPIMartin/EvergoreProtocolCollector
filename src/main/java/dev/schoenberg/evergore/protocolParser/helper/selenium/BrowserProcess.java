package dev.schoenberg.evergore.protocolParser.helper.selenium;

import java.util.Optional;

import org.openqa.selenium.HasCapabilities;
import org.openqa.selenium.WebDriver;

public final class BrowserProcess {
	private static final String FIREFOX_PROCESS_ID = "moz:processID";

	private BrowserProcess() {}

	public static Optional<ProcessHandle> of(WebDriver driver) {
		Object id = ((HasCapabilities) driver).getCapabilities().getCapability(FIREFOX_PROCESS_ID);
		return Optional.ofNullable((Number) id).map(Number::longValue).flatMap(ProcessHandle::of);
	}
}
