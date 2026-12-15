package app.swapr.listing.dto;

/** The approximate place of a listing: a point and the city it is in. */
public record LocationRequest(Double latitude, Double longitude, String city, String region, String countryCode) {
}
