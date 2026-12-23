CREATE TABLE listing_photos (
    listing_id uuid    NOT NULL REFERENCES listings (id) ON DELETE CASCADE,
    position   integer NOT NULL,
    photo_id   uuid    NOT NULL,
    PRIMARY KEY (listing_id, position)
);
