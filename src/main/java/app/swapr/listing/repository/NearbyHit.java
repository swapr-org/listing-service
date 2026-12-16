package app.swapr.listing.repository;

import java.util.UUID;

/** A listing ID with its exact distance in metres from the search point. */
public interface NearbyHit {

  /** Returns the listing ID. */
  UUID getId();

  /** Returns the distance in metres. */
  double getDistance();
}
