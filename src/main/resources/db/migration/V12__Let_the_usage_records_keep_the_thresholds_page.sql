CREATE TABLE `usage_record_with_thresholds_view` (
	`id` INTEGER PRIMARY KEY,
	`account_key` VARCHAR NOT NULL,
	`at_epoch_millis` INTEGER NOT NULL,
	`what` VARCHAR NOT NULL CHECK (`what` IN ('LOGIN', 'PAGE_LOAD', 'LOGOUT', 'VIEW_OVERVIEW', 'VIEW_BANK', 'VIEW_STORAGE',
		'VIEW_EXPLANATION', 'VIEW_ADMIN', 'VIEW_PASSWORD_CHANGE', 'VIEW_NONE', 'VIEW_STOCK', 'VIEW_THRESHOLDS', 'LAST_COLUMN_SWITCH',
		'OVERVIEW_SORT', 'LEDGER_SORT', 'LEDGER_PAGE', 'NOTICE_UNDERSTOOD')),
	`detail` VARCHAR
);

INSERT INTO `usage_record_with_thresholds_view` (`id`, `account_key`, `at_epoch_millis`, `what`, `detail`)
SELECT `id`, `account_key`, `at_epoch_millis`, `what`, `detail` FROM `usage_record`;

DROP TABLE `usage_record`;

ALTER TABLE `usage_record_with_thresholds_view` RENAME TO `usage_record`;

CREATE INDEX `usage_record_account_key_at_epoch_millis_idx` ON `usage_record` (`account_key`, `at_epoch_millis`);
