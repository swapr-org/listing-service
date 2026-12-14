package app.swapr.listing.dto;

import java.util.List;
import java.util.UUID;

/** A category in the taxonomy tree returned by user-service. */
public record CategoryNode(UUID id, String name, boolean leaf, List<CategoryNode> children) {
}
