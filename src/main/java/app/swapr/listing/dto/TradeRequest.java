package app.swapr.listing.dto;

import java.util.List;
import java.util.UUID;

/** The body for marking a set of items traded together. */
public record TradeRequest(UUID tradeId, List<UUID> itemIds) {
}
