package app.swapr.listing.dto;

import java.util.List;

/** Every candidate listing within a radius, nearest first. */
public record CandidateListings(List<CandidateListing> listings) {
}
