CREATE TABLE `collection` (
	`id` INTEGER PRIMARY KEY,
	`started_at_epoch_millis` INTEGER NOT NULL UNIQUE,
	`kind` VARCHAR NOT NULL CHECK (`kind` IN ('DAILY', 'BY_HAND')),
	`protocols` VARCHAR CHECK (`protocols` IN ('STORED', 'NOT_READ', 'NOT_STORED')),
	`protocols_at_epoch_millis` INTEGER,
	`bank_added` INTEGER CHECK (`bank_added` >= 0),
	`storage_added` INTEGER CHECK (`storage_added` >= 0),
	`recompute` VARCHAR CHECK (`recompute` IN ('SUCCEEDED', 'FAILED')),
	`recompute_at_epoch_millis` INTEGER,
	`stock` VARCHAR CHECK (`stock` IN ('READ', 'NOT_READ')),
	`stock_at_epoch_millis` INTEGER,
	`ended_at_epoch_millis` INTEGER,
	CHECK ((`protocols` IS NULL) = (`protocols_at_epoch_millis` IS NULL)),
	CHECK ((`recompute` IS NULL) = (`recompute_at_epoch_millis` IS NULL)),
	CHECK ((`stock` IS NULL) = (`stock_at_epoch_millis` IS NULL)),
	CHECK ((`bank_added` IS NOT NULL) = COALESCE(`protocols` = 'STORED', 0)),
	CHECK ((`storage_added` IS NOT NULL) = COALESCE(`protocols` = 'STORED', 0))
);
