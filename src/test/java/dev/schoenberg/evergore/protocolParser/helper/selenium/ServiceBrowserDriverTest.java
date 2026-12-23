package dev.schoenberg.evergore.protocolParser.helper.selenium;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static java.util.Arrays.stream;
import static java.util.stream.Collectors.joining;
import static org.assertj.core.api.Assertions.assertThat;

class ServiceBrowserDriverTest {
	@TempDir
	Path directory;

	@Test
	void theServiceStartsTheDriverOnThePathAndShowsItsOutputOnTheErrorStream() throws Exception {
		driverThatSays("driver on the path");

		String errorStream = errorStreamOfTheServicesBrowserStart();

		assertThat(errorStream).contains("driver on the path");
	}

	@Test
	void aDriverPinnedByItsSystemPropertyIsStartedInsteadOfTheOneOnThePath() throws Exception {
		driverThatSays("driver on the path");
		Path pinned = executableThatSays(Files.createDirectory(directory.resolve("pinned")), "pinned driver");

		String errorStream = errorStreamOfTheServicesBrowserStart("-Dwebdriver.gecko.driver=" + pinned);

		assertThat(errorStream).contains("pinned driver").doesNotContain("driver on the path");
	}

	private void driverThatSays(String line) throws IOException {
		executableThatSays(directory, line);
	}

	private static Path executableThatSays(Path directory, String line) throws IOException {
		Path driver = Files.writeString(directory.resolve("geckodriver"), "#!/bin/sh\necho '" + line + "'\n");
		driver.toFile().setExecutable(true);
		return driver;
	}

	private String errorStreamOfTheServicesBrowserStart(String... jvmArguments) throws Exception {
		Path errorStream = directory.resolve("error-stream.txt");
		new ProcessBuilder(command(jvmArguments))
				.redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.redirectError(errorStream.toFile())
				.directory(directory.toFile())
				.start()
				.waitFor();
		return Files.readString(errorStream);
	}

	private List<String> command(String... jvmArguments) {
		List<String> command = new ArrayList<>(List.of("/usr/bin/env", "-i", "PATH=" + directory, "HOME=" + directory, "SE_OFFLINE=true", "SE_AVOID_STATS=true"));
		command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
		command.addAll(List.of(jvmArguments));
		command.addAll(List.of("-cp", absoluteClassPath(), ServiceBrowserStart.class.getName()));
		return command;
	}

	private static String absoluteClassPath() {
		return stream(System.getProperty("java.class.path").split(File.pathSeparator)).map(each -> new File(each).getAbsolutePath()).collect(joining(File.pathSeparator));
	}
}
