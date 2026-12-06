CREATE UNIQUE INDEX IF NOT EXISTS customers_name_parts_contact_idx
    ON customers (first_name, last_name, address, phone) NULLS NOT DISTINCT;
