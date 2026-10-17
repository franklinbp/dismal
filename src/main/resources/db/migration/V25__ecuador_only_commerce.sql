-- Preserve historical records and balances; disable retired commercial options.
UPDATE price_lists SET enabled = FALSE WHERE type IN ('PE_FINAL', 'PE_DISTRIBUTOR');
UPDATE price_lists SET name = 'Precio al publico (USD)' WHERE type = 'EC_FINAL';
UPDATE price_lists SET name = 'Precio distribuidor mayorista (USD)' WHERE type = 'EC_DISTRIBUTOR';
UPDATE customer_markets SET active = FALSE, primary_market = FALSE WHERE country <> 'EC';
UPDATE payment_accounts
SET active = FALSE, default_account = FALSE, public_for_storefront = FALSE
WHERE country_code = 'PE' OR currency = 'PEN';
