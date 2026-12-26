package app.swapr.listing.dto;

/**
 * The body for creating or replacing a listing; enums and the category arrive as text to be checked. The location
 * may be left out when replacing, which keeps the stored one.
 */
public record ListingRequest(String title, String description, String categoryId, String condition,
    String valueBand, LocationRequest location) {
}
