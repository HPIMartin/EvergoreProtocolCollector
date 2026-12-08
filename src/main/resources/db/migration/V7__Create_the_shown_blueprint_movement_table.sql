CREATE TABLE `shown_blueprint_movement` (
	`id` INTEGER PRIMARY KEY,
	`at_epoch_millis` INTEGER NOT NULL,
	`avatar` VARCHAR NOT NULL,
	`quantity` INTEGER NOT NULL,
	`item` VARCHAR NOT NULL,
	`quality` INTEGER NOT NULL,
	`type` VARCHAR NOT NULL CHECK (`type` IN ('Einlagerung', 'Entnahme'))
);
