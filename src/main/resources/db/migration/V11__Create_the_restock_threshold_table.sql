CREATE TABLE `restock_threshold` (
	`id` INTEGER PRIMARY KEY,
	`item` VARCHAR NOT NULL,
	`quality` INTEGER NOT NULL CHECK (`quality` >= -1),
	`variant` VARCHAR NOT NULL CHECK (`variant` IN ('', '+1')),
	`threshold` INTEGER NOT NULL CHECK (`threshold` BETWEEN 1 AND 1000000),
	UNIQUE (`item`, `quality`, `variant`)
);
