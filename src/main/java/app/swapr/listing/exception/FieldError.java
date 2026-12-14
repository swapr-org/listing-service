package app.swapr.listing.exception;

/** One invalid request field, named by its JSON property. */
public record FieldError(String field, String message) {
}
