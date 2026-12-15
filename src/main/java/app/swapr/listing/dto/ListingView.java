package app.swapr.listing.dto;

/** A listing as shown to one kind of caller. */
public sealed interface ListingView permits ListingResponse, PublicListingResponse {
}
