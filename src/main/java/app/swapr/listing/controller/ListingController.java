package app.swapr.listing.controller;

import app.swapr.listing.dto.ListingPage;
import app.swapr.listing.dto.ListingRequest;
import app.swapr.listing.dto.ListingResponse;
import app.swapr.listing.dto.ListingView;
import app.swapr.listing.dto.NearbyListingPage;
import app.swapr.listing.exception.ConflictException;
import app.swapr.listing.exception.ForbiddenException;
import app.swapr.listing.exception.NotFoundException;
import app.swapr.listing.exception.TaxonomyUnavailableException;
import app.swapr.listing.exception.TradeServiceUnavailableException;
import app.swapr.listing.exception.ValidationException;
import app.swapr.listing.service.ListingService;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/listings")
class ListingController {

  private final ListingService listingService;

  ListingController(ListingService listingService) {
    this.listingService = listingService;
  }

  @PostMapping
  ResponseEntity<ListingResponse> create(@AuthenticationPrincipal Jwt jwt, @RequestBody ListingRequest request)
      throws ValidationException, TaxonomyUnavailableException {
    ListingResponse created = listingService.create(userId(jwt), jwt.getTokenValue(), request);
    return ResponseEntity.created(URI.create("/v1/listings/" + created.id())).body(created);
  }

  @GetMapping
  NearbyListingPage nearby(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String latitude,
      @RequestParam(required = false) String longitude, @RequestParam(required = false) String radiusKm,
      @RequestParam(required = false) String categoryId, @RequestParam(required = false) String cursor,
      @RequestParam(required = false) String limit) throws ValidationException, TaxonomyUnavailableException {
    return listingService.nearby(userId(jwt), jwt.getTokenValue(), latitude, longitude, radiusKm, categoryId,
        cursor, limit);
  }

  @GetMapping("/me")
  ListingPage mine(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String cursor,
      @RequestParam(required = false) Integer limit) throws ValidationException {
    return listingService.mine(userId(jwt), cursor, limit);
  }

  @GetMapping("/{id}")
  ListingView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestParam(required = false) String latitude, @RequestParam(required = false) String longitude)
      throws NotFoundException, ValidationException {
    return listingService.get(userId(jwt), id, latitude, longitude);
  }

  @PutMapping("/{id}")
  ListingResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
      @RequestBody ListingRequest request) throws NotFoundException, ForbiddenException, ConflictException,
      ValidationException, TaxonomyUnavailableException {
    return listingService.update(userId(jwt), jwt.getTokenValue(), id, request);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id)
      throws NotFoundException, ForbiddenException, ConflictException, TradeServiceUnavailableException {
    listingService.withdraw(userId(jwt), id);
  }

  private static UUID userId(Jwt jwt) {
    return UUID.fromString(jwt.getSubject());
  }
}
