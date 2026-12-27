package app.swapr.listing.dto;

import app.swapr.listing.model.Listing;
import app.swapr.listing.model.ValueBand;
import java.util.UUID;

/** A user's available listing, as another service sees it. */
public record OwnedListing(UUID id, UUID categoryId, ValueBand valueBand) {

  /** Maps a listing. */
  public static OwnedListing from(Listing listing) {
    return new OwnedListing(listing.id(), listing.categoryId(), listing.valueBand());
  }
}
