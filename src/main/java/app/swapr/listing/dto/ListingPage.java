package app.swapr.listing.dto;

import java.util.List;

/** One page of a user's own listings; {@code nextCursor} is null on the last page. */
public record ListingPage(List<ListingResponse> items, String nextCursor) {
}
