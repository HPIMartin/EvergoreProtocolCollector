package dev.schoenberg.evergore.protocolParser;

import java.io.File;
import java.nio.file.Path;

import org.openqa.selenium.HasCapabilities;
import org.openqa.selenium.WebDriver;

public final class FirefoxProfile {
	private static final String PROFILE_CAPABILITY = "moz:profile";

	private FirefoxProfile() {}

	public static Path of(WebDriver driver) {
		Object profile = ((HasCapabilities) driver).getCapabilities().getCapability(PROFILE_CAPABILITY);
		return Path.of(String.valueOf(profile));
	}

	public static Path browsersDirectoryOfThisCheckout() {
		return new File("build/tmp/browsers").toPath().toAbsolutePath();
	}
}
