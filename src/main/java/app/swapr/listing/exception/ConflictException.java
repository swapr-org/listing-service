package app.swapr.listing.exception;

/** Thrown when the resource's state does not allow the request, carrying the detail to report. */
public class ConflictException extends RuntimeException {

  /** Creates the exception with the detail shown to the caller. */
  public ConflictException(String detail) {
    super(detail);
  }
}
