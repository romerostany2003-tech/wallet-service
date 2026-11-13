ALTER TABLE accounts
    ADD CONSTRAINT uk_account_business_identity
    UNIQUE (owner_id, owner_type, account_type, currency);