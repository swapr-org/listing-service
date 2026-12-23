package app.swapr.listing.util;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** The current time at the database's microsecond precision. */
public final class Now {

  private Now() {
  }

  /** Returns the clock's instant truncated to microseconds. */
  public static Instant of(Clock clock) {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
