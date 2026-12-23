package app.swapr.listing.exception;

import java.util.List;
import java.util.UUID;

/** Thrown when the resource's state does not allow the request, carrying the detail to report. */
public class ConflictException extends RuntimeException {

  private final List<UUID> itemIds;

  /** Creates the exception with the detail shown to the caller. */
  public ConflictException(String detail) {
    this(detail, List.of());
  }

  /** Creates the exception with the detail and the IDs of the items that caused it. */
  public ConflictException(String detail, List<UUID> itemIds) {
    super(detail);
    this.itemIds = List.copyOf(itemIds);
  }

  /** Returns the offending item IDs, empty when the conflict names none. */
  public List<UUID> itemIds() {
    return itemIds;
  }
}
