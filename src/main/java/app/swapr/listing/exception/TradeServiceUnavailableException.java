package app.swapr.listing.exception;

/** Thrown when trade-service cannot cancel a withdrawn item's offers, carrying the detail to report. */
public class TradeServiceUnavailableException extends RuntimeException {

  /** Creates the exception with the detail shown to the caller. */
  public TradeServiceUnavailableException(String detail) {
    super(detail);
  }
}
