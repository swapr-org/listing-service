package app.swapr.listing.service;

import app.swapr.listing.exception.ConflictException;
import app.swapr.listing.exception.ForbiddenException;
import app.swapr.listing.exception.NotFoundException;
import app.swapr.listing.model.Listing;
import app.swapr.listing.model.ListingStatus;
import app.swapr.listing.repository.ListingRepository;
import java.util.UUID;

final class ListingAccess {

  private ListingAccess() {
  }

  static Listing ownedBy(ListingRepository listingRepository, UUID callerId, UUID id)
      throws NotFoundException, ForbiddenException {
    Listing listing = listingRepository.findById(id).orElseThrow(ListingAccess::notFound);
    if (!listing.ownerId().equals(callerId)) {
      if (listing.status() != ListingStatus.AVAILABLE) {
        throw notFound();
      }
      throw new ForbiddenException("You can only change your own listings.");
    }
    return listing;
  }

  static Listing editable(ListingRepository listingRepository, UUID callerId, UUID id)
      throws NotFoundException, ForbiddenException, ConflictException {
    Listing listing = ownedBy(listingRepository, callerId, id);
    if (listing.status() != ListingStatus.AVAILABLE) {
      throw new ConflictException("Only an available listing can be edited.");
    }
    return listing;
  }

  static NotFoundException notFound() {
    return new NotFoundException("Listing not found.");
  }
}
