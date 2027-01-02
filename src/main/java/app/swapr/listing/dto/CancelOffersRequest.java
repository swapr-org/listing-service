package app.swapr.listing.dto;

import java.util.List;
import java.util.UUID;

/** The body asking trade-service to cancel the pending offers that hold any of the items. */
public record CancelOffersRequest(List<UUID> itemIds) {
}
