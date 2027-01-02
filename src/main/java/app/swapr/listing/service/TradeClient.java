package app.swapr.listing.service;

import app.swapr.listing.exception.TradeServiceUnavailableException;
import java.util.UUID;

/** Reaches the offers trade-service holds. */
public interface TradeClient {

  /** Cancels every pending offer that holds the item; repeating it changes nothing. */
  void cancelOffers(UUID itemId) throws TradeServiceUnavailableException;
}
