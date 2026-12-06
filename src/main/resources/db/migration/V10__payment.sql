-- Pagamenti e scadenze: rate di una fattura in entrata oppure scadenze manuali (senza fattura).
-- ledger_entry_id e' la riga di brogliaccio generata alla conferma: se la riga viene eliminata il pagamento resta invariato.
CREATE TABLE `payment` (
    `id`              bigint(20)   NOT NULL AUTO_INCREMENT,
    `invoice_id`      bigint(20)   NULL,
    `due_date`        date         NOT NULL,
    `payment_date`    date         NULL,
    `payment_method`  tinyint(4)   NOT NULL COMMENT '0=BANK, 1=CASH',
    `bank_id`         bigint(20)   NULL,
    `amount`          double       NOT NULL,
    `description`     varchar(255) NULL,
    `reason`          varchar(100) NULL,
    `payment_type`    tinyint(4)   NULL COMMENT '0=DEPOSIT, 1=BALANCE',
    `notes`           varchar(255) NULL,
    `ledger_entry_id` bigint(20)   NULL,
    `archived`        boolean      NOT NULL DEFAULT false,
    `archived_date`   datetime     NULL,
    `created_date`    datetime     NOT NULL,
    `updated_date`    datetime     NOT NULL,
    PRIMARY KEY (`id`),
    KEY (`invoice_id`),
    KEY (`due_date`),
    KEY (`archived`),
    UNIQUE KEY `uk_payment_ledger_entry` (`ledger_entry_id`),
    CONSTRAINT `fk_payment_invoice` FOREIGN KEY (`invoice_id`) REFERENCES `incoming_invoice` (`id`) ON DELETE CASCADE,
    CONSTRAINT `fk_payment_bank` FOREIGN KEY (`bank_id`) REFERENCES `bank` (`id`),
    CONSTRAINT `fk_payment_ledger_entry` FOREIGN KEY (`ledger_entry_id`) REFERENCES `ledger` (`id`) ON DELETE SET NULL
);
