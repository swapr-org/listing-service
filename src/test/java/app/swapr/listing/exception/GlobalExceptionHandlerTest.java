package app.swapr.listing.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

class GlobalExceptionHandlerTest {

  private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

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
