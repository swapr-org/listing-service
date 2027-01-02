package app.swapr.listing.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class GlobalExceptionHandler {

  @ExceptionHandler(ValidationException.class)
  ProblemDetail invalid(ValidationException exception, HttpServletRequest request) {
    ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    problem.setProperty("errors", exception.errors());
    return problem;
  }

  @ExceptionHandler(NotFoundException.class)
  ProblemDetail notFound(NotFoundException exception, HttpServletRequest request) {
    return problem(HttpStatus.NOT_FOUND, exception.getMessage(), request);
  }

  @ExceptionHandler(ForbiddenException.class)
  ProblemDetail forbidden(ForbiddenException exception, HttpServletRequest request) {
    return problem(HttpStatus.FORBIDDEN, exception.getMessage(), request);
  }

  @ExceptionHandler(ConflictException.class)
  ProblemDetail conflict(ConflictException exception, HttpServletRequest request) {
    ProblemDetail problem = problem(HttpStatus.CONFLICT, exception.getMessage(), request);
    if (!exception.itemIds().isEmpty()) {
      problem.setProperty("itemIds", exception.itemIds());
    }
    return problem;
  }

  @ExceptionHandler(OptimisticLockingFailureException.class)
  ProblemDetail staleListing(OptimisticLockingFailureException exception, HttpServletRequest request) {
    return problem(HttpStatus.CONFLICT, "The listing changed while this request ran. Load it and retry.", request);
  }

  @ExceptionHandler({TaxonomyUnavailableException.class, PhotoStorageUnavailableException.class,
      TradeServiceUnavailableException.class})
  ProblemDetail unavailable(RuntimeException exception, HttpServletRequest request) {
    return problem(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage(), request);
  }

  private static ProblemDetail problem(HttpStatus status, String detail, HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
    problem.setInstance(URI.create(request.getRequestURI()));
    return problem;
  }
}
