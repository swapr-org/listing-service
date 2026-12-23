package app.swapr.listing.dto;

import java.util.List;

/** The body setting a listing's photos, cover first; the IDs arrive as text to be checked. */
public record PhotoListRequest(List<String> photoIds) {
}
