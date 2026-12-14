CREATE EXTENSION IF NOT EXISTS postgis;

CREATE TABLE listings (
    id           uuid PRIMARY KEY,
    owner_id     uuid                  NOT NULL,
    title        text                  NOT NULL,
    description  text                  NOT NULL,
    category_id  uuid                  NOT NULL,
    condition    text                  NOT NULL,
    value_band   text                  NOT NULL,
    status       text                  NOT NULL,
    location     geography(Point,4326) NOT NULL,
    city_name    text                  NOT NULL,
    region       text,
    country_code text                  NOT NULL,
    created_at   timestamptz           NOT NULL,
    updated_at   timestamptz           NOT NULL
);

CREATE INDEX listings_owner_created_idx ON listings (owner_id, created_at DESC, id DESC);

CREATE INDEX listings_location_idx ON listings USING GIST (location);
