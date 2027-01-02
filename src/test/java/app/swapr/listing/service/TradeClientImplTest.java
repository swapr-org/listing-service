package app.swapr.listing.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import app.swapr.listing.exception.TradeServiceUnavailableException;
import java.io.IOException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

class TradeClientImplTest {

  private static final UUID ITEM = UUID.randomUUID();
  private static final String URL = "http://trade-service/internal/v1/offers/cancel";
  private static final String UNAVAILABLE =
      "The listing is withdrawn, but its offers could not be cancelled. Try again.";

  private MockRestServiceServer server;
  private TradeClient tradeClient;

  @BeforeEach
  void setUp() {
    RestClient.Builder builder = RestClient.builder().baseUrl("http://trade-service");
    server = MockRestServiceServer.bindTo(builder).build();
    tradeClient = new TradeClientImpl(builder.build(), "internal-token");
  }

  @Test
  void sendsTheItemIdWithTheInternalToken() {
    server.expect(requestTo(URL))
        .andExpect(method(HttpMethod.POST))
        .andExpect(header("X-Internal-Token", "internal-token"))
        .andExpect(content().json(
            """
            {"itemIds":["%s"]}
            """.formatted(ITEM)))
        .andRespond(withNoContent());

    tradeClient.cancelOffers(ITEM);

    server.verify();
  }

  @ParameterizedTest
  @ValueSource(ints = {200, 302, 401, 500})
  void anyOtherStatusBecomesUnavailable(int status) {
    assertUnavailableAfter(withStatus(HttpStatus.valueOf(status)));
  }

  @Test
  void failedConnectionBecomesUnavailable() {
    assertUnavailableAfter(withException(new IOException("refused")));
  }

  @Test
  void missingTradeServiceAddressBecomesUnavailable() {
    TradeClient unconfigured = new TradeClientImpl(RestClient.builder().baseUrl("").build(), "internal-token");

    assertThatThrownBy(() -> unconfigured.cancelOffers(ITEM))
        .isInstanceOf(TradeServiceUnavailableException.class);
  }

  private void assertUnavailableAfter(ResponseCreator response) {
    server.expect(requestTo(URL)).andRespond(response);

    assertThatThrownBy(() -> tradeClient.cancelOffers(ITEM))
        .isInstanceOf(TradeServiceUnavailableException.class)
        .hasMessage(UNAVAILABLE);
  }
}
