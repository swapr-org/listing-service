package app.swapr.listing.util;

/** Approximate distances as users see them. */
public final class Kilometres {

  private static final double METRES_PER_KM = 1000.0;

  private Kilometres() {
  }

  /** Rounds a distance to the nearest whole kilometre, with a floor of 1. */
  public static int fromMetres(double metres) {
    return (int) Math.max(1, Math.round(metres / METRES_PER_KM));
  }
}
