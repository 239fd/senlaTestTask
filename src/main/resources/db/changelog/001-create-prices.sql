--liquibase formatted sql

--changeset senlatest:001-create-prices
CREATE TABLE prices (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    symbol     VARCHAR(20)     NOT NULL,
    price      NUMERIC(38, 18) NOT NULL,
    fetched_at TIMESTAMPTZ     NOT NULL,
    CONSTRAINT chk_prices_positive_price CHECK (price > 0),
    CONSTRAINT uq_prices_symbol_fetched_at UNIQUE (symbol, fetched_at)
);

--rollback DROP TABLE prices;
