package app.swapr.listing.dto;

import app.swapr.listing.model.ValueBand;
import app.swapr.listing.repository.CandidateHit;
import java.util.UUID;

/** A listing another service can rank, with its exact distance from the search point. */
public record CandidateListing(UUID id, UUID ownerId, UUID categoryId, ValueBand valueBand,
    double distanceMetres) {

  /** Maps a repository row. */
  public static CandidateListing from(CandidateHit hit) {
    return new CandidateListing(hit.getId(), hit.getOwnerId(), hit.getCategoryId(), hit.getValueBand(),
        hit.getDistance());
  }
}
