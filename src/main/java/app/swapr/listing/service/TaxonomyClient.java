package app.swapr.listing.service;

import app.swapr.listing.exception.TaxonomyUnavailableException;
import java.util.UUID;

/** Asks user-service about the category taxonomy. */
public interface TaxonomyClient {

  /** Returns whether the category exists and is a leaf, calling user-service with the caller's token. */
  boolean isLeaf(String bearerToken, UUID categoryId) throws TaxonomyUnavailableException;
}
