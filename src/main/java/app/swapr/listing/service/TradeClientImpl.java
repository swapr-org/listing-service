package app.swapr.listing.service;

import app.swapr.listing.dto.CancelOffersRequest;
import app.swapr.listing.exception.TradeServiceUnavailableException;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class TradeClientImpl implements TradeClient {

  private static final String UNAVAILABLE =
      "The listing is withdrawn, but its offers could not be cancelled. Try again.";

  private final RestClient restClient;
  private final String internalToken;

  TradeClientImpl(RestClient tradeServiceClient, @Value("${swapr.internal-token}") String internalToken) {
    this.restClient = tradeServiceClient;
    this.internalToken = internalToken;
  }

  @Override
  public void cancelOffers(UUID itemId) throws TradeServiceUnavailableException {
    try {
      HttpStatusCode status = restClient.post()
          .uri("/internal/v1/offers/cancel")
          .header("X-Internal-Token", internalToken)
          .body(new CancelOffersRequest(List.of(itemId)))
          .retrieve()
          .toBodilessEntity()
          .getStatusCode();
      if (!status.isSameCodeAs(HttpStatus.NO_CONTENT)) {
        throw new TradeServiceUnavailableException(UNAVAILABLE);
      }
    } catch (RestClientException | IllegalArgumentException e) {
      throw new TradeServiceUnavailableException(UNAVAILABLE);
    }
  }
}
