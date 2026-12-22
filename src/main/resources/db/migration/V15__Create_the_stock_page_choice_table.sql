CREATE TABLE `stock_page_choice` (
	`id` INTEGER PRIMARY KEY,
	`item` VARCHAR NOT NULL,
	`quality` INTEGER NOT NULL CHECK (`quality` >= -1),
	`variant` VARCHAR NOT NULL CHECK (`variant` IN ('', '+1')),
	`shown` INTEGER NOT NULL CHECK (`shown` IN (0, 1)),
	UNIQUE (`item`, `quality`, `variant`)
);
