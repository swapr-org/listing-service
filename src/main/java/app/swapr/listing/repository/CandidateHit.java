package app.swapr.listing.repository;

import app.swapr.listing.model.ValueBand;
import java.util.UUID;

/** A listing the feed can rank, with its exact distance in metres from the search point. */
public interface CandidateHit {

  /** Returns the listing ID. */
  UUID getId();

  /** Returns the owner's user ID. */
  UUID getOwnerId();

  /** Returns the category ID. */
  UUID getCategoryId();

  /** Returns the value band. */
  ValueBand getValueBand();

  /** Returns the distance in metres. */
  double getDistance();
}
