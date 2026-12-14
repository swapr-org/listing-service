package app.swapr.listing.exception;

/** Thrown when the category check cannot be completed, carrying the detail to report. */
public class TaxonomyUnavailableException extends RuntimeException {

  /** Creates the exception with the detail shown to the caller. */
  public TaxonomyUnavailableException(String detail) {
    super(detail);
  }
}
