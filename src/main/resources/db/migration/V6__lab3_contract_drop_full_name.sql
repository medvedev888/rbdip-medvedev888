DROP TRIGGER customers_sync_names ON customers;
DROP FUNCTION sync_customer_names();

ALTER TABLE customers
    ALTER COLUMN first_name SET NOT NULL,
    ALTER COLUMN last_name SET NOT NULL;

ALTER TABLE customers
    DROP CONSTRAINT customers_first_name_present,
    DROP CONSTRAINT customers_last_name_present,
    DROP CONSTRAINT customers_contact_key,
    DROP COLUMN full_name,
    ADD CONSTRAINT customers_contact_key UNIQUE USING INDEX customers_name_parts_contact_idx;
