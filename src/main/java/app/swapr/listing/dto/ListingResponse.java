package app.swapr.listing.dto;

import app.swapr.listing.model.Condition;
import app.swapr.listing.model.Listing;
import app.swapr.listing.model.ListingStatus;
import app.swapr.listing.model.ValueBand;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;

/** A listing as its owner sees it. */
public record ListingResponse(UUID id, UUID ownerId, String title, String description, UUID categoryId,
    Condition condition, ValueBand valueBand, ListingStatus status, CityResponse city, Instant createdAt,
    Instant updatedAt, List<PhotoResponse> photos) implements ListingView {

  /** Builds the owner view of a listing. */
  public static ListingResponse from(Listing listing, BiFunction<UUID, UUID, String> photoUrl) {
    return new ListingResponse(listing.id(), listing.ownerId(), listing.title(), listing.description(),
        listing.categoryId(), listing.condition(), listing.valueBand(), listing.status(),
        new CityResponse(listing.cityName(), listing.region(), listing.countryCode()), listing.createdAt(),
        listing.updatedAt(), PhotoResponse.allOf(listing, photoUrl));
  }
}
