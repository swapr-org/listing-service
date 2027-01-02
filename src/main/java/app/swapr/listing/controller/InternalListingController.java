package app.swapr.listing.controller;

import app.swapr.listing.exception.NotFoundException;
import app.swapr.listing.exception.PhotoStorageUnavailableException;
import app.swapr.listing.service.ListingService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/users")
class InternalListingController {

  private final ListingService listingService;

  InternalListingController(ListingService listingService) {
    this.listingService = listingService;
  }

  @DeleteMapping("/{userId}/listings")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteListings(@PathVariable UUID userId) throws NotFoundException, PhotoStorageUnavailableException {
    listingService.deleteAllByOwner(userId);
  }
}
