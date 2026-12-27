package app.swapr.listing.controller;

import app.swapr.listing.dto.CandidateListings;
import app.swapr.listing.dto.OwnedListings;
import app.swapr.listing.exception.ValidationException;
import app.swapr.listing.service.ListingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1")
class InternalFeedController {

  private final ListingService listingService;

  InternalFeedController(ListingService listingService) {
    this.listingService = listingService;
  }

  @GetMapping("/listings")
  CandidateListings candidates(@RequestParam(required = false) String latitude,
      @RequestParam(required = false) String longitude, @RequestParam(required = false) String radiusKm,
      @RequestParam(required = false) String excludeOwnerId) throws ValidationException {
    return listingService.candidates(latitude, longitude, radiusKm, excludeOwnerId);
  }

  @GetMapping("/users/{userId}/listings")
  OwnedListings availableByOwner(@PathVariable String userId) throws ValidationException {
    return listingService.availableByOwner(userId);
  }
}
