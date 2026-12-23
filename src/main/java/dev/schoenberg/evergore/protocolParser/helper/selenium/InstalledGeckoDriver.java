package dev.schoenberg.evergore.protocolParser.helper.selenium;

import java.io.File;
import java.io.OutputStream;
import java.util.Optional;

import org.openqa.selenium.firefox.GeckoDriverService;
import org.openqa.selenium.os.ExecutableFinder;

import static java.lang.System.getProperty;
import static org.openqa.selenium.firefox.GeckoDriverService.GECKO_DRIVER_EXE_PROPERTY;
import static org.openqa.selenium.firefox.GeckoDriverService.GECKO_DRIVER_NAME;

final class InstalledGeckoDriver {
	private InstalledGeckoDriver() {}

	static GeckoDriverService writingTo(OutputStream log) {
		GeckoDriverService.Builder service = new GeckoDriverService.Builder().withLogOutput(log);
		pinnedOrOnThePath().ifPresent(service::usingDriverExecutable);
		return service.build();
	}

	private static Optional<File> pinnedOrOnThePath() {
		return Optional.ofNullable(getProperty(GECKO_DRIVER_EXE_PROPERTY, new ExecutableFinder().find(GECKO_DRIVER_NAME))).map(File::new);
	}
}
