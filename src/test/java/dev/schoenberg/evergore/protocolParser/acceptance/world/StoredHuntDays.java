package dev.schoenberg.evergore.protocolParser.acceptance.world;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import dev.schoenberg.evergore.protocolParser.businessLogic.metaInformation.MetaInformationKey;

public class StoredHuntDays {
	private static final int BUSY_MILLIS = 5000;
	private static final String KEY_PREFIX = MetaInformationKey.getHuntDays("").id;

	private final ScenarioDatabase database;

	public StoredHuntDays(ScenarioDatabase database) {
		this.database = database;
	}

	public int remove() {
		String url = "jdbc:sqlite:" + database.file() + "?busy_timeout=" + BUSY_MILLIS;
		try (Connection connection = DriverManager.getConnection(url);
				PreparedStatement deletion = connection.prepareStatement("DELETE FROM metaInformation WHERE substr(\"key\", 1, length(?)) = ?")) {
			deletion.setString(1, KEY_PREFIX);
			deletion.setString(2, KEY_PREFIX);
			return deletion.executeUpdate();
		} catch (SQLException e) {
			throw new IllegalStateException(e);
		}
	}
}
