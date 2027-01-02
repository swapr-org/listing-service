package app.swapr.listing.service;

import app.swapr.listing.dto.CandidateListings;
import app.swapr.listing.dto.ListingPage;
import app.swapr.listing.dto.ListingRequest;
import app.swapr.listing.dto.ListingResponse;
import app.swapr.listing.dto.ListingView;
import app.swapr.listing.dto.NearbyListingPage;
import app.swapr.listing.dto.OwnedListings;
import app.swapr.listing.dto.PublicListingPage;
import app.swapr.listing.dto.TradeRequest;
import app.swapr.listing.exception.ConflictException;
import app.swapr.listing.exception.ForbiddenException;
import app.swapr.listing.exception.NotFoundException;
import app.swapr.listing.exception.PhotoStorageUnavailableException;
import app.swapr.listing.exception.TaxonomyUnavailableException;
import app.swapr.listing.exception.TradeServiceUnavailableException;
import app.swapr.listing.exception.ValidationException;
import java.util.UUID;

/** Creates, edits, withdraws and reads listings. */
public interface ListingService {

  /** Creates an available listing owned by the caller. */
  ListingResponse create(UUID callerId, String bearerToken, ListingRequest request)
      throws ValidationException, TaxonomyUnavailableException;

  /**
   * Returns the owner view to the owner and the public view of an available listing to anyone else. The public
   * view carries the distance from the point when both coordinates are sent.
   */
  ListingView get(UUID callerId, UUID id, String latitude, String longitude)
      throws NotFoundException, ValidationException;

  /** Replaces the editable fields of the caller's available listing. */
  ListingResponse update(UUID callerId, String bearerToken, UUID id, ListingRequest request)
      throws NotFoundException, ForbiddenException, ConflictException, ValidationException,
      TaxonomyUnavailableException;

  /**
   * Withdraws the caller's listing and cancels the pending offers that hold it. Withdrawing a withdrawn listing only
   * cancels the offers again.
   */
  void withdraw(UUID callerId, UUID id)
      throws NotFoundException, ForbiddenException, ConflictException, TradeServiceUnavailableException;

  /** Marks every requested item traded under the trade ID, or none; repeating a trade changes nothing. */
  void trade(TradeRequest request) throws ValidationException, ConflictException;

  /** Returns a page of the caller's listings in every status, newest first. */
  ListingPage mine(UUID callerId, String cursor, Integer limit) throws ValidationException;

  /** Returns a page of one user's available listings in the public view, newest first. */
  PublicListingPage availableListings(UUID userId, String cursor, String limit) throws ValidationException;

  /** Returns a page of other users' available listings within a radius of a point, nearest first. */
  NearbyListingPage nearby(UUID callerId, String bearerToken, String latitude, String longitude, String radiusKm,
      String categoryId, String cursor, String limit) throws ValidationException, TaxonomyUnavailableException;

  /** Returns every available listing within a radius of a point, except one user's own, nearest first. */
  CandidateListings candidates(String latitude, String longitude, String radiusKm, String excludeOwnerId)
      throws ValidationException;

  /** Returns every available listing of one user, newest first. */
  OwnedListings availableByOwner(String userId) throws ValidationException;

  /** Hard-deletes every listing the user owns, with its photo files. Works only under the {@code qa} profile. */
  void deleteAllByOwner(UUID ownerId) throws NotFoundException, PhotoStorageUnavailableException;
}
