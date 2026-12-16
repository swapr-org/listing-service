package app.swapr.listing.service;

import app.swapr.listing.exception.TaxonomyUnavailableException;
import java.util.Set;
import java.util.UUID;

/** Asks user-service about the category taxonomy. */
public interface TaxonomyClient {

  /** Returns whether the category exists and is a leaf, calling user-service with the caller's token. */
  boolean isLeaf(String bearerToken, UUID categoryId) throws TaxonomyUnavailableException;

  /** Returns the IDs of the leaf categories at or beneath a category, empty when the category is unknown. */
  Set<UUID> leavesUnder(String bearerToken, UUID categoryId) throws TaxonomyUnavailableException;
}
