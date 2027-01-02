package app.swapr.listing.dto;

import java.util.List;

/** One page of a user's available listings; {@code nextCursor} is null on the last page. */
public record PublicListingPage(List<PublicListingResponse> items, String nextCursor) {
}
