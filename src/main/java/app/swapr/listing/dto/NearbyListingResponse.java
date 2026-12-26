package app.swapr.listing.dto;

import app.swapr.listing.model.Condition;
import app.swapr.listing.model.Listing;
import app.swapr.listing.util.Kilometres;
import java.time.Instant;
import java.util.UUID;
import java.util.function.BiFunction;

/** A listing in a nearby browse result, with its approximate distance and without value band or location. */
public record NearbyListingResponse(UUID id, UUID ownerId, String title, String description, UUID categoryId,
    Condition condition, CityResponse city, Instant createdAt, Instant updatedAt, int distanceKm,
    PhotoResponse coverPhoto) {

  /** Builds the nearby view of a listing, with its distance in whole kilometres. */
  public static NearbyListingResponse from(Listing listing, double distanceMetres,
      BiFunction<UUID, UUID, String> photoUrl) {
    return new NearbyListingResponse(listing.id(), listing.ownerId(), listing.title(), listing.description(),
        listing.categoryId(), listing.condition(),
        new CityResponse(listing.cityName(), listing.region(), listing.countryCode()), listing.createdAt(),
        listing.updatedAt(), Kilometres.fromMetres(distanceMetres),
        PhotoResponse.coverOf(listing, photoUrl));
  }
}
