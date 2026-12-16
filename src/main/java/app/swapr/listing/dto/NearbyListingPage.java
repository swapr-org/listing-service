package app.swapr.listing.dto;

import java.util.List;

/** One page of nearby listings; {@code nextCursor} is null on the last page. */
public record NearbyListingPage(List<NearbyListingResponse> items, String nextCursor) {
}
