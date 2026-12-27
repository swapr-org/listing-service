package app.swapr.listing.dto;

import java.util.List;

/** Every available listing of one user, newest first. */
public record OwnedListings(List<OwnedListing> listings) {
}
