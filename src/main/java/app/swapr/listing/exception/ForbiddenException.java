package app.swapr.listing.exception;

/** Thrown when the caller may not change the resource, carrying the detail to report. */
public class ForbiddenException extends RuntimeException {

  /** Creates the exception with the detail shown to the caller. */
  public ForbiddenException(String detail) {
    super(detail);
  }
}
