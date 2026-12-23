package app.swapr.listing.dto;

import app.swapr.listing.model.Condition;
import app.swapr.listing.model.Listing;
import java.time.Instant;
import java.util.UUID;
import java.util.function.BiFunction;

/** A listing in a nearby browse result, with its approximate distance and without value band or location. */
public record NearbyListingResponse(UUID id, UUID ownerId, String title, String description, UUID categoryId,
    Condition condition, CityResponse city, Instant createdAt, Instant updatedAt, int distanceKm,
    PhotoResponse coverPhoto) {

  private static final double METRES_PER_KM = 1000.0;

  /** Builds the nearby view of a listing, rounding its distance to whole kilometres with a floor of 1. */
  public static NearbyListingResponse from(Listing listing, double distanceMetres,
      BiFunction<UUID, UUID, String> photoUrl) {
    int distanceKm = (int) Math.max(1, Math.round(distanceMetres / METRES_PER_KM));
    return new NearbyListingResponse(listing.id(), listing.ownerId(), listing.title(), listing.description(),
        listing.categoryId(), listing.condition(),
        new CityResponse(listing.cityName(), listing.region(), listing.countryCode()), listing.createdAt(),
        listing.updatedAt(), distanceKm,
        PhotoResponse.coverOf(listing, photoUrl));
  }
}
