CREATE TABLE `exactSums` (
	`storedKey` VARCHAR NOT NULL,
	`key` VARCHAR NOT NULL,
	`value` VARCHAR,
	PRIMARY KEY (`storedKey`),
	CONSTRAINT `every_stored_sum_converts_to_its_exact_unit` CHECK (`value` IS NOT NULL)
);

WITH `sums` (`stored_prefix`, `prefix`, `in_gold`) AS (
	VALUES ('bank_placement_', 'bank_placement_', 0),
		('bank_withdrawl_', 'bank_withdrawal_', 0),
		('storage_placement_', 'storage_placement_', 1),
		('storage_withdrawl_', 'storage_withdrawal_', 1),
		('storage_donation_', 'storage_donation_', 1),
		('storage_craft_subsidy_', 'storage_craft_subsidy_', 1)
), `stored` AS (
	SELECT `metaInformation`.`key` AS `stored_key`,
		`sums`.`prefix` || substr(`metaInformation`.`key`, length(`sums`.`stored_prefix`) + 1) AS `key`,
		`metaInformation`.`value` AS `value`,
		`sums`.`in_gold` AS `in_gold`,
		CASE WHEN json_valid(`metaInformation`.`value`) THEN json_type(`metaInformation`.`value`) END AS `number`
	FROM `metaInformation`
	JOIN `sums` ON substr(`metaInformation`.`key`, 1, length(`sums`.`stored_prefix`)) = `sums`.`stored_prefix`
)
INSERT INTO `exactSums` (`storedKey`, `key`, `value`)
SELECT `stored_key`, `key`,
	CASE
		WHEN `in_gold` = 0 AND `number` = 'integer' THEN `value`
		WHEN `in_gold` = 1 AND `number` IN ('integer', 'real') AND abs(CAST(`value` AS REAL)) < 9000000000000
			THEN CAST(CAST(round(CAST(`value` AS REAL) * 1000) AS INTEGER) AS VARCHAR)
	END
FROM `stored`;

DELETE FROM `metaInformation` WHERE `key` IN (SELECT `storedKey` FROM `exactSums`);

INSERT INTO `metaInformation` (`key`, `value`) SELECT `key`, `value` FROM `exactSums`;

DROP TABLE `exactSums`;
