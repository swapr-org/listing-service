package app.swapr.listing.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/** Where to PUT a photo and the headers the client must send with it. */
public record PhotoUploadResponse(UUID photoId, String uploadUrl, Map<String, String> headers, Instant expiresAt) {
}
