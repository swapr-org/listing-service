package app.swapr.listing.dto;

/** The body asking for a URL to upload one photo to. */
public record PhotoUploadRequest(String contentType, Long sizeBytes) {
}
