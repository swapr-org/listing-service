package app.swapr.listing.dto;

import app.swapr.listing.model.Condition;
import app.swapr.listing.model.Listing;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;

/** A listing as other users see it, without its value band or status; the distance is null without a point. */
public record PublicListingResponse(UUID id, UUID ownerId, String title, String description, UUID categoryId,
    Condition condition, CityResponse city, Instant createdAt, Instant updatedAt,
    List<PhotoResponse> photos, Integer distanceKm) implements ListingView {

  /** Builds the public view of a listing. */
  public static PublicListingResponse from(Listing listing, BiFunction<UUID, UUID, String> photoUrl,
      Integer distanceKm) {
    return new PublicListingResponse(listing.id(), listing.ownerId(), listing.title(), listing.description(),
        listing.categoryId(), listing.condition(),
        new CityResponse(listing.cityName(), listing.region(), listing.countryCode()), listing.createdAt(),
        listing.updatedAt(), PhotoResponse.allOf(listing, photoUrl), distanceKm);
  }
}
