CREATE FUNCTION split_customer_name(full_name TEXT)
RETURNS TABLE (first_name TEXT, last_name TEXT)
LANGUAGE SQL IMMUTABLE STRICT
AS $$
    SELECT CASE WHEN separator BETWEEN 2 AND length(full_name) - 1
                THEN left(full_name, separator - 1) ELSE full_name END,
           CASE WHEN separator BETWEEN 2 AND length(full_name) - 1
                THEN substr(full_name, separator + 1) ELSE '' END
    FROM (SELECT strpos(full_name, ' ') AS separator) AS name_position
$$;

CREATE FUNCTION sync_customer_names()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.full_name IS NOT NULL THEN
        IF TG_OP = 'INSERT' OR NEW.full_name IS DISTINCT FROM OLD.full_name
           OR NEW.first_name IS NULL OR NEW.last_name IS NULL THEN
            SELECT first_name, last_name INTO NEW.first_name, NEW.last_name
            FROM split_customer_name(NEW.full_name);
            RETURN NEW;
        END IF;
    END IF;

    NEW.full_name := CASE WHEN NEW.last_name = '' THEN NEW.first_name
                          ELSE NEW.first_name || ' ' || NEW.last_name END;
    RETURN NEW;
END
$$;

ALTER TABLE customers
    ADD COLUMN first_name VARCHAR(255),
    ADD COLUMN last_name VARCHAR(255),
    ADD CONSTRAINT customers_first_name_present CHECK (first_name IS NOT NULL) NOT VALID,
    ADD CONSTRAINT customers_last_name_present CHECK (last_name IS NOT NULL) NOT VALID,
    ADD CONSTRAINT customers_name_length CHECK (
        length(first_name) + length(last_name) + CASE WHEN last_name = '' THEN 0 ELSE 1 END <= 255
    ) NOT VALID;

CREATE TRIGGER customers_sync_names
    BEFORE INSERT OR UPDATE ON customers
    FOR EACH ROW EXECUTE FUNCTION sync_customer_names();
