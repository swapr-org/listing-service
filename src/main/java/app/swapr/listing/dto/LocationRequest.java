package app.swapr.listing.dto;

import app.swapr.listing.model.Listing;

/** The approximate place of a listing: a point and the city it is in. */
public record LocationRequest(Double latitude, Double longitude, String city, String region, String countryCode) {

  /** Maps a stored listing to the place it is at. */
  public static LocationRequest from(Listing listing) {
    return new LocationRequest(listing.location().getY(), listing.location().getX(), listing.cityName(),
        listing.region(), listing.countryCode());
  }
}
