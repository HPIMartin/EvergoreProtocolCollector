CREATE TABLE `stock_reading` (
	`id` INTEGER PRIMARY KEY,
	`read_at_epoch_millis` INTEGER NOT NULL UNIQUE,
	`gildenkasse_gold` INTEGER NOT NULL CHECK (`gildenkasse_gold` >= 0)
);

CREATE TABLE `stock_holding` (
	`id` INTEGER PRIMARY KEY,
	`reading_id` INTEGER NOT NULL,
	`storage` VARCHAR NOT NULL CHECK (`storage` IN ('STADTLAGER', 'GILDENLAGER')),
	`item` VARCHAR NOT NULL,
	`quality` INTEGER NOT NULL CHECK (`quality` >= -1),
	`variant` VARCHAR NOT NULL CHECK (`variant` IN ('', '+1')),
	`quantity` INTEGER NOT NULL CHECK (`quantity` > 0),
	UNIQUE (`reading_id`, `storage`, `item`, `quality`, `variant`)
);
