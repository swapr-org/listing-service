package app.swapr.listing.controller;

import app.swapr.listing.dto.TradeRequest;
import app.swapr.listing.exception.ConflictException;
import app.swapr.listing.exception.ValidationException;
import app.swapr.listing.service.ListingService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/items")
class InternalTradeController {

  private final ListingService listingService;

  InternalTradeController(ListingService listingService) {
    this.listingService = listingService;
  }

  @PostMapping("/trade")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void trade(@RequestBody TradeRequest request) throws ValidationException, ConflictException {
    listingService.trade(request);
  }
}
