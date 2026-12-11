CREATE TABLE `account_with_trader` (
	`id` VARCHAR NOT NULL,
	`avatar` VARCHAR NOT NULL,
	`name_key` VARCHAR NOT NULL,
	`password_hash` VARCHAR NOT NULL,
	`password_state` VARCHAR NOT NULL CHECK (`password_state` IN ('ISSUED', 'CHOSEN')),
	`role` VARCHAR NOT NULL DEFAULT 'MEMBER' CHECK (`role` IN ('MEMBER', 'TRADER', 'ADMIN')),
	`last_login_epoch_millis` INTEGER,
	PRIMARY KEY (`id`)
);

INSERT INTO `account_with_trader` (`id`, `avatar`, `name_key`, `password_hash`, `password_state`, `role`, `last_login_epoch_millis`)
SELECT `id`, `avatar`, `name_key`, `password_hash`, `password_state`, `role`, `last_login_epoch_millis` FROM `account`;

DROP TABLE `account`;

ALTER TABLE `account_with_trader` RENAME TO `account`;

CREATE UNIQUE INDEX `account_name_key_idx` ON `account` (`name_key`);
