package app.swapr.listing.exception;

/** Thrown when photo storage cannot be read, carrying the detail to report. */
public class PhotoStorageUnavailableException extends RuntimeException {

  /** Creates the exception with the detail shown to the caller. */
  public PhotoStorageUnavailableException(String detail) {
    super(detail);
  }
}
