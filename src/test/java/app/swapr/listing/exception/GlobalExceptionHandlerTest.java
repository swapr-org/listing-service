package app.swapr.listing.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

  @Test
  void conflictOverItemsNamesThem() {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/internal/v1/items/trade");
    UUID itemId = UUID.randomUUID();

    ProblemDetail problem = handler.conflict(new ConflictException("Taken.", List.of(itemId)), request);

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
    assertThat(problem.getProperties()).containsEntry("itemIds", List.of(itemId));
  }

  @Test
  void conflictWithoutItemsHasNoItemIds() {
    MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/v1/listings/42");

    ProblemDetail problem = handler.conflict(new ConflictException("Not available."), request);

    assertThat(problem.getProperties()).isNull();
  }

  @Test
  void failedOfferCancelBecomesUnavailableWithItsDetail() {
    MockHttpServletRequest request = new MockHttpServletRequest("DELETE", "/v1/listings/42");

    ProblemDetail problem = handler.unavailable(new TradeServiceUnavailableException("Try again."), request);

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE.value());
    assertThat(problem.getDetail()).isEqualTo("Try again.");
  }

  @Test
  void saveOverStaleListingBecomesConflict() {
    MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/v1/listings/42");
    ObjectOptimisticLockingFailureException stale =
        new ObjectOptimisticLockingFailureException("Listing", UUID.randomUUID());

    ProblemDetail problem = handler.staleListing(stale, request);

    assertThat(problem.getStatus()).isEqualTo(HttpStatus.CONFLICT.value());
    assertThat(problem.getDetail()).contains("changed");
    assertThat(problem.getInstance()).isEqualTo(URI.create("/v1/listings/42"));
  }
}
