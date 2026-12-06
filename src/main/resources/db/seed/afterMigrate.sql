-- Dataset minimo dell'ambiente "integration" (profilo Spring "integration").
-- Girato da Flyway dopo ogni migrate, su un DB appena ricreato: non va mai usato su staging o produzione.
-- Le giacenze non sono scritte a mano: nascono dai trigger (acquisti, vendite, rettifiche), come nell'applicazione.
-- Le date sono relative a oggi, così i dati restano "freschi" a ogni ricostruzione.

SET @today = CURDATE();
SET @now = NOW();
SET @rdate = DATE_SUB(@today, INTERVAL 3 DAY);
SET @ryear = YEAR(@rdate);

-- ANAGRAFICHE
INSERT INTO `bank` (`id`, `name`) VALUES (1, 'Intesa Sanpaolo'), (2, 'UniCredit');
INSERT INTO `supplier` (`id`, `name`) VALUES (1, 'Musicdistribution Srl'), (2, 'Strumenti Rossi SpA');

INSERT INTO `category` (`id`, `name`, `parent_category_id`) VALUES
  (1, 'Chitarre', NULL),
  (2, 'Elettriche', 1),
  (3, 'Accessori', NULL),
  (4, 'Corde', 3),
  (5, 'Amplificatori', NULL),
  (6, 'Effetti', NULL);
INSERT INTO `brand` (`id`, `name`) VALUES (1, 'Fender'), (2, 'Ibanez'), (3, 'D''Addario'), (4, 'Marshall');

INSERT INTO `customer` (`id`, `first_name`, `last_name`, `address`, `zip_code`, `city`, `province`, `document_type`,
                        `document_number`, `tax_code`, `created_date`, `updated_date`, `archived`, `archived_date`) VALUES
  (1, 'Mario', 'Rossi', 'Via Roma 1', '15057', 'Tortona', 'AL', 'Carta d''identità', 'CA00000AA', 'RSSMRA80A01L304X', @now, @now, false, NULL),
  (2, 'Laura', 'Bianchi', 'Corso Alessandria 20', '20121', 'Milano', 'MI', NULL, NULL, NULL, @now, @now, false, NULL),
  (3, 'Luca', 'Verdi', 'Via Garibaldi 5', '15100', 'Alessandria', 'AL', 'Patente', 'AL1234567', NULL, @now, @now, false, NULL),
  (4, 'Anna', 'Neri', 'Via Dante 9', '16121', 'Genova', 'GE', NULL, NULL, NULL, @now, @now, true, @now);

-- PRODOTTI NUOVI (la giacenza arriva da fatture, vendite e rettifiche)
INSERT INTO `product` (`id`, `code`, `internal_code`, `category_id`, `brand_id`, `description`, `condition_id`, `price`,
                       `reorder_point`, `notes`, `created_date`, `updated_date`) VALUES
  (1, '0123456789012', 'G0000001N', 2, 1, 'Stratocaster Player', 0, 899.00, 2, NULL, @now, @now),
  (2, '0123456789029', 'G0000002N', 4, 3, 'Corde acustiche 012-053', 0, 9.90, 10, 'Sotto scorta dopo le vendite', @now, @now),
  (3, NULL, 'G0000003N', 5, 4, 'Amplificatore MG30', 0, 189.00, NULL, NULL, @now, @now),
  (4, NULL, 'G0000004N', 3, NULL, 'Cavo jack 3 m', 0, 12.50, NULL, 'Senza marca', @now, @now),
  (5, '0123456789050', 'G0000005N', 6, 2, 'Overdrive TS9', 0, 119.00, NULL, 'Giacenza zero (fattura archiviata)', @now, @now);

-- FATTURE: completata, bozza, archiviata
INSERT INTO `purchase` (`id`, `date`, `amount`, `notes`, `created_date`, `updated_date`, `completed_date`, `archived_date`, `status`, `archived`) VALUES
  (1, DATE_SUB(@today, INTERVAL 40 DAY), 4079.50, NULL, @now, @now, @now, NULL, 2, false),
  (2, DATE_SUB(@today, INTERVAL 5 DAY), 289.00, 'In attesa di verifica', @now, @now, NULL, NULL, 0, false),
  (3, DATE_SUB(@today, INTERVAL 60 DAY), 640.00, 'Annullata', @now, @now, @now, @now, 2, true);
INSERT INTO `incoming_invoice` (`id`, `supplier_id`, `number`) VALUES
  (1, 1, 'FT-2026/101'), (2, 2, 'A-554'), (3, 1, 'FT-2026/087');
INSERT INTO `purchase_item` (`purchase_id`, `product_id`, `vat`, `purchase_price`, `quantity`, `created_date`, `updated_date`) VALUES
  (1, 1, 22.00, 500.00, 5, @now, @now),
  (1, 2, 22.00, 4.50, 8, @now, @now),
  (2, 3, 22.00, 100.00, 2, @now, @now),
  (2, 4, 22.00, 4.45, 20, @now, @now),
  (3, 5, 22.00, 160.00, 4, @now, @now);

-- RICEVUTE DELL'USATO (i prodotti usati nascono con la ricevuta)
INSERT INTO `product` (`id`, `code`, `internal_code`, `category_id`, `brand_id`, `description`, `condition_id`, `price`,
                       `reorder_point`, `notes`, `created_date`, `updated_date`) VALUES
  (6, NULL, 'G0000006U', 2, 2, 'RG550 anni 90', 1, 450.00, NULL, NULL, @now, @now),
  (7, NULL, 'G0000007U', 6, 2, 'Phaser PH-10', 1, 85.00, NULL, NULL, @now, @now),
  (8, NULL, 'G0000008U', 5, 4, 'Combo JCM 900', 1, 700.00, NULL, NULL, @now, @now),
  (9, NULL, 'G0000009U', 2, 1, 'Telecaster Squier', 1, 220.00, NULL, NULL, @now, @now),
  (10, NULL, 'G0000010U', 6, 3, 'Accordatore a pedale', 1, 35.00, NULL, NULL, @now, @now);

INSERT INTO `purchase` (`id`, `date`, `amount`, `notes`, `created_date`, `updated_date`, `completed_date`, `archived_date`, `status`, `archived`) VALUES
  (4, @rdate, 230.00, NULL, @now, @now, @now, NULL, 2, false),
  (5, DATE_SUB(@today, INTERVAL 1 DAY), 400.00, NULL, @now, @now, NULL, NULL, 0, false),
  (6, DATE_SUB(@today, INTERVAL 2 DAY), 110.00, NULL, @now, @now, NULL, NULL, 1, false),
  (7, @rdate, 30.00, NULL, @now, @now, @now, NULL, 2, false);

INSERT INTO `used_receipt` (`id`, `internal_code`, `number`, `year`, `last_letter_index`, `customer_id`, `customer_first_name`,
                            `customer_last_name`, `customer_address`, `customer_zip_code`, `customer_city`, `customer_province`,
                            `customer_document_type`, `customer_document_number`, `customer_tax_code`) VALUES
  -- registrata (completata, con numero)
  (4, 'G000000004R', 1, @ryear, 2, 1, 'Mario', 'Rossi', 'Via Roma 1', '15057', 'Tortona', 'AL', 'Carta d''identità', 'CA00000AA', 'RSSMRA80A01L304X'),
  -- bozza
  (5, 'G000000005R', NULL, NULL, 0, 2, 'Laura', 'Bianchi', 'Corso Alessandria 20', '20121', 'Milano', 'MI', NULL, NULL, NULL),
  -- confermata (lettere assegnate, ancora da registrare)
  (6, 'G000000006R', NULL, NULL, 1, 3, 'Luca', 'Verdi', 'Via Garibaldi 5', '15100', 'Alessandria', 'AL', 'Patente', 'AL1234567', NULL),
  -- registrata, secondo numero dell'anno
  (7, 'G000000007R', 2, @ryear, 1, 1, 'Mario', 'Rossi', 'Via Roma 1', '15057', 'Tortona', 'AL', 'Carta d''identità', 'CA00000AA', 'RSSMRA80A01L304X');
INSERT INTO `used_receipt_counter` (`year`, `last_number`) VALUES (@ryear, 2);

INSERT INTO `purchase_item` (`purchase_id`, `product_id`, `vat`, `purchase_price`, `quantity`, `letter`, `created_date`, `updated_date`) VALUES
  (4, 6, 0.00, 150.00, 1, 'A', @now, @now),
  (4, 7, 0.00, 80.00, 1, 'B', @now, @now),
  (5, 8, 0.00, 400.00, 1, NULL, @now, @now),
  (6, 9, 0.00, 110.00, 1, 'A', @now, @now),
  (7, 10, 0.00, 30.00, 1, 'A', @now, @now);

-- VENDITE (scalano la giacenza tramite trigger)
INSERT INTO `sale` (`product_id`, `date`, `vat`, `sale_price`, `quantity`, `receipt_number`, `notes`, `created_date`, `updated_date`) VALUES
  (2, DATE_SUB(@now, INTERVAL 10 DAY), 22.00, 9.90, 5, '101', NULL, @now, @now),
  (1, DATE_SUB(@now, INTERVAL 7 DAY), 22.00, 899.00, 1, '102', NULL, @now, @now),
  (7, DATE_SUB(@now, INTERVAL 1 DAY), 22.00, 85.00, 1, '103', 'Venduto', @now, @now);

-- RETTIFICA GIACENZA (4 a sistema dopo la vendita, 3 contate)
INSERT INTO `stock_adjustment` (`product_id`, `previous_stock`, `counted_stock`, `quantity`, `reason`, `created_date`, `updated_date`) VALUES
  (1, 4, 3, -1, 'Chitarra danneggiata in negozio', @now, @now);

-- BROGLIACCIO
INSERT INTO `ledger` (`date`, `invoice_number`, `invoice_date`, `description`, `reason`, `receipt_number`, `bank_id`, `movement_type`,
                      `payment_method`, `payment_type`, `amount`, `notes`, `created_date`, `updated_date`, `completed_date`,
                      `archived_date`, `status`, `archived`, `used_receipt_id`) VALUES
  (DATE_SUB(@today, INTERVAL 38 DAY), 'FT-2026/101', DATE_SUB(@today, INTERVAL 40 DAY), 'Pagamento fattura fornitore', 'Musicdistribution', NULL, 1, 1, 0, NULL, 4079.50, NULL, @now, @now, @now, NULL, 2, false, NULL),
  (DATE_SUB(@today, INTERVAL 7 DAY), NULL, NULL, 'Incasso vendite', NULL, '102', NULL, 0, 1, NULL, 899.00, NULL, @now, @now, @now, NULL, 2, false, NULL),
  (DATE_SUB(@today, INTERVAL 6 DAY), NULL, NULL, 'Versamento incassi', NULL, NULL, 2, 0, 0, 0, 500.00, NULL, @now, @now, @now, NULL, 2, false, NULL),
  (DATE_SUB(@today, INTERVAL 1 DAY), NULL, NULL, 'Spese varie', 'Cancelleria', NULL, NULL, 1, 1, NULL, 35.00, 'Da confermare', @now, @now, NULL, NULL, 0, false, NULL),
  (DATE_SUB(@today, INTERVAL 20 DAY), NULL, NULL, 'Rimborso errato', NULL, NULL, NULL, 1, 1, NULL, 20.00, NULL, @now, @now, @now, @now, 2, true, NULL),
  (@rdate, NULL, NULL, 'Pagato materiale usato', 'Rossi Mario', '1/26', NULL, 1, 1, NULL, 230.00, NULL, @now, @now, @now, NULL, 2, false, 4),
  (@rdate, NULL, NULL, 'Pagato materiale usato', 'Rossi Mario', '2/26', NULL, 1, 1, NULL, 30.00, NULL, @now, @now, @now, NULL, 2, false, 7);

-- SCADENZIARIO: rate della fattura completata (pagata, scaduta, futura), rate di una bozza e scadenze manuali
INSERT INTO `payment` (`invoice_id`, `due_date`, `payment_date`, `payment_method`, `bank_id`, `amount`, `description`, `reason`,
                       `payment_type`, `notes`, `archived`, `archived_date`, `created_date`, `updated_date`) VALUES
  (1, DATE_SUB(@today, INTERVAL 12 DAY), DATE_SUB(@today, INTERVAL 12 DAY), 0, 1, 1359.84, NULL, NULL, NULL, NULL, false, NULL, @now, @now),
  (1, DATE_SUB(@today, INTERVAL 3 DAY), NULL, 0, 1, 1359.83, NULL, NULL, NULL, NULL, false, NULL, @now, @now),
  (1, DATE_ADD(@today, INTERVAL 27 DAY), NULL, 0, 2, 1359.83, NULL, NULL, NULL, NULL, false, NULL, @now, @now),
  (2, DATE_ADD(@today, INTERVAL 25 DAY), NULL, 1, NULL, 144.50, NULL, NULL, NULL, NULL, false, NULL, @now, @now),
  (2, DATE_ADD(@today, INTERVAL 55 DAY), NULL, 1, NULL, 144.50, NULL, NULL, NULL, NULL, false, NULL, @now, @now),
  (NULL, DATE_SUB(@today, INTERVAL 5 DAY), NULL, 0, 2, 350.00, 'Rata finanziamento', 'Finanziaria', 1, 'Scaduta', false, NULL, @now, @now),
  (NULL, DATE_ADD(@today, INTERVAL 3 DAY), NULL, 0, 1, 900.00, 'Affitto negozio', 'Locazione', 0, 'In scadenza', false, NULL, @now, @now),
  (NULL, DATE_ADD(@today, INTERVAL 15 DAY), NULL, 1, NULL, 120.00, 'Assicurazione', 'Generali', 1, NULL, false, NULL, @now, @now),
  (NULL, DATE_SUB(@today, INTERVAL 8 DAY), DATE_SUB(@today, INTERVAL 8 DAY), 0, 1, 75.00, 'Bolletta luce', 'Energia', 1, NULL, false, NULL, @now, @now),
  (NULL, DATE_SUB(@today, INTERVAL 30 DAY), NULL, 1, NULL, 60.00, 'Scadenza inserita per errore', NULL, 1, NULL, true, @now, @now, @now);

-- AUDIT
INSERT INTO `audit_log` (`created_date`, `username`, `entity_type`, `entity_id`, `product_id`, `operation`, `field`, `old_value`, `new_value`) VALUES
  (@now, 'seed', 'Product', 1, 1, 'CREATE', NULL, NULL, NULL),
  (@now, 'seed', 'Product', 1, 1, 'UPDATE', 'price', '849.00', '899.00'),
  (@now, 'seed', 'UsedReceipt', 4, NULL, 'CREATE', NULL, NULL, NULL);
