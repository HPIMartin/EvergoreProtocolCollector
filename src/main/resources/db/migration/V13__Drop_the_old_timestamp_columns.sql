CREATE TABLE `bankEntries_by_instant` (
	`id` VARCHAR NOT NULL,
	`timeStampEpochMillis` INTEGER NOT NULL,
	`avatar` VARCHAR NOT NULL,
	`amount` INTEGER NOT NULL,
	`type` VARCHAR NOT NULL,
	PRIMARY KEY (`id`)
);

INSERT INTO `bankEntries_by_instant` (`id`, `timeStampEpochMillis`, `avatar`, `amount`, `type`)
SELECT `id`,
	COALESCE(`timeStampEpochMillis`, CAST(strftime('%s', substr(`timeStamp`, 1, 19)) AS INTEGER) * 1000 + CAST(substr(`timeStamp`, 21, 6) AS INTEGER)),
	`avatar`, `amount`, `type`
FROM `bankEntries` ORDER BY `rowid`;

DROP TABLE `bankEntries`;

ALTER TABLE `bankEntries_by_instant` RENAME TO `bankEntries`;

CREATE INDEX `bankEntries_avatar_timeStampEpochMillis_idx` ON `bankEntries` (`avatar`, `timeStampEpochMillis`);

CREATE TABLE `storageEntries_by_instant` (
	`id` VARCHAR NOT NULL,
	`timeStampEpochMillis` INTEGER NOT NULL,
	`avatar` VARCHAR NOT NULL,
	`quantity` INTEGER NOT NULL,
	`name` VARCHAR NOT NULL,
	`quality` INTEGER NOT NULL,
	`type` VARCHAR NOT NULL,
	PRIMARY KEY (`id`)
);

INSERT INTO `storageEntries_by_instant` (`id`, `timeStampEpochMillis`, `avatar`, `quantity`, `name`, `quality`, `type`)
SELECT `id`,
	COALESCE(`timeStampEpochMillis`, CAST(strftime('%s', substr(`timeStamp`, 1, 19)) AS INTEGER) * 1000 + CAST(substr(`timeStamp`, 21, 6) AS INTEGER)),
	`avatar`, `quantity`, `name`, `quality`, `type`
FROM `storageEntries` ORDER BY `rowid`;

DROP TABLE `storageEntries`;

ALTER TABLE `storageEntries_by_instant` RENAME TO `storageEntries`;

CREATE INDEX `storageEntries_avatar_timeStampEpochMillis_idx` ON `storageEntries` (`avatar`, `timeStampEpochMillis`);

WITH `berlin` AS (
	SELECT substr(`value`, 7, 4) || '-' || substr(`value`, 4, 2) || '-' || substr(`value`, 1, 2) || substr(`value`, 11) AS `minute`,
		date(substr(`value`, 7, 4) || '-04-01', 'weekday 0', '-7 days') AS `summer_starts`,
		date(substr(`value`, 7, 4) || '-11-01', 'weekday 0', '-7 days') AS `summer_ends`
	FROM `metaInformation`
	WHERE `key` = 'last_updated' AND `value` GLOB '[0-9][0-9].[0-9][0-9].[0-9][0-9][0-9][0-9] [0-9][0-9]:[0-9][0-9]'
), `utc` AS (
	SELECT CASE WHEN `minute` >= `summer_starts` || ' 03:00' AND `minute` < `summer_ends` || ' 03:00'
			THEN strftime('%s', `minute`, '-2 hours') * 1000
			ELSE strftime('%s', `minute`, '-1 hour') * 1000 END AS `first_pass`,
		CASE WHEN `minute` >= `summer_ends` || ' 02:00' AND `minute` < `summer_ends` || ' 03:00'
			THEN strftime('%s', `minute`, '-1 hour') * 1000 END AS `second_pass`
	FROM `berlin`
	WHERE strftime('%Y-%m-%d %H:%M', `minute`, '+0 days') = `minute`
)
INSERT OR REPLACE INTO `metaInformation` (`key`, `value`)
SELECT 'last_updated_at', CAST(`first_pass` AS VARCHAR)
FROM `utc`
WHERE NOT EXISTS (
	SELECT 1 FROM `metaInformation`
	WHERE `key` = 'last_updated_at' AND `value` NOT GLOB '*[^0-9]*'
		AND CAST(`value` AS INTEGER) / 60000 IN (`first_pass` / 60000, `second_pass` / 60000)
);

DELETE FROM `metaInformation` WHERE `key` = 'last_updated';
