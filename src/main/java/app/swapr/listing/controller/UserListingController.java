package app.swapr.listing.controller;

import app.swapr.listing.dto.PublicListingPage;
import app.swapr.listing.exception.ValidationException;
import app.swapr.listing.service.ListingService;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/users/{userId}/listings")
class UserListingController {

  private final ListingService listingService;

  UserListingController(ListingService listingService) {
    this.listingService = listingService;
  }

  @GetMapping
  PublicListingPage available(@PathVariable UUID userId, @RequestParam(required = false) String cursor,
      @RequestParam(required = false) String limit) throws ValidationException {
    return listingService.availableListings(userId, cursor, limit);
  }
}
