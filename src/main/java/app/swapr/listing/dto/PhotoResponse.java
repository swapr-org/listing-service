package app.swapr.listing.dto;

import app.swapr.listing.model.Listing;
import java.util.List;
import java.util.UUID;
import java.util.function.BiFunction;

/** One photo of a listing with a temporary URL to fetch it from. */
public record PhotoResponse(UUID id, String url) {

  /** Builds the listing's photos in order, with URLs made from the listing and photo IDs. */
  public static List<PhotoResponse> allOf(Listing listing, BiFunction<UUID, UUID, String> url) {
    return listing.photoIds().stream().map(id -> of(listing, id, url)).toList();
  }

  /** Builds the listing's first photo, or null when it has none. */
  public static PhotoResponse coverOf(Listing listing, BiFunction<UUID, UUID, String> url) {
    return listing.photoIds().stream().findFirst().map(id -> of(listing, id, url)).orElse(null);
  }

  private static PhotoResponse of(Listing listing, UUID id, BiFunction<UUID, UUID, String> url) {
    return new PhotoResponse(id, url.apply(listing.id(), id));
  }
}
