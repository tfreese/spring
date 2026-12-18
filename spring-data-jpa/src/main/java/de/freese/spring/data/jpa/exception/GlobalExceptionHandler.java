package de.freese.spring.data.jpa.exception;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * @author Thomas Freese
 * @since 29.01.2024
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static String lastNode(final Path path) {
        String last = null;

        for (final Path.Node node : path) {
            last = node.getName();
        }

        return last;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handle(final Exception ex, final WebRequest request) {
        LOGGER.error(ex.getMessage(), ex);

        return buildResponseEntity(
                HttpStatus.INTERNAL_SERVER_ERROR,
                URI.create("/problems/internal-error"),
                "Internal server error",
                ex.getMessage(),
                null,
                request);
    }

    // @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    // public ResponseEntity<ProblemDetail> handleAccessDeniedException(final AccessDeniedException ex, final WebRequest request) {
    //     LOGGER.error(ex.getMessage(), ex);
    //
    //     return buildResponseEntity(
    //             HttpStatus.FORBIDDEN,
    //             URI.create("/problems/security-error"),
    //             "Access denied",
    //             ex.getMessage(),
    //             null,
    //             request);
    // }

    // @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    // public ResponseEntity<ProblemDetail> handleAuthenticationException(final AuthenticationException ex, final WebRequest request) {
    //     LOGGER.error(ex.getMessage(), ex);
    //
    //     return buildResponseEntity(
    //             HttpStatus.UNAUTHORIZED,
    //             URI.create("/problems/security-error"),
    //             "Unauthorized",
    //             ex.getMessage(),
    //             null,
    //             request);
    // }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(final ConstraintViolationException ex, final WebRequest request) {
        LOGGER.warn(ex.getMessage(), ex);

        final List<Map<String, String>> errors = ex.getConstraintViolations().stream()
                .map(cv -> Map.of(
                        "field", String.valueOf(lastNode(cv.getPropertyPath())),
                        "message", cv.getMessage()))
                .toList();

        return buildResponseEntity(
                HttpStatus.BAD_REQUEST,
                URI.create("/problems/validation-error"),
                "Validation failed",
                "Input validation failed",
                errors,
                request);
    }

    @ExceptionHandler(ObjectNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(final ObjectNotFoundException ex, final WebRequest request) {
        LOGGER.error(ex.getMessage(), ex);

        return buildResponseEntity(
                HttpStatus.NOT_FOUND,
                URI.create("/problems/not-found"),
                "Resource not found",
                ex.getMessage(),
                null,
                request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(final MethodArgumentNotValidException ex, final WebRequest request) {
        LOGGER.warn(ex.getMessage(), ex);

        final List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> Map.of(
                        "field", fe.getField(),
                        "message", String.valueOf(fe.getDefaultMessage())))
                .toList();

        return buildResponseEntity(
                HttpStatus.BAD_REQUEST,
                URI.create("/problems/validation-error"),
                "Validation failed",
                "Input validation failed",
                errors,
                request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    protected ResponseEntity<ProblemDetail> handleMethodArgumentTypeMismatch(final MethodArgumentTypeMismatchException ex, final WebRequest request) {
        final String message = "The parameter '%s' of value '%s' could not be converted to type '%s'".formatted(
                ex.getName(),
                ex.getValue(),
                Optional.ofNullable(ex.getRequiredType()).map(Class::getSimpleName).orElse("unknown")
        );

        return buildResponseEntity(
                HttpStatus.BAD_REQUEST,
                URI.create("/problems/validation-error"),
                "Method argument type mismatch",
                message,
                null,
                request);
    }

    private ResponseEntity<ProblemDetail> buildResponseEntity(final HttpStatus httpStatus,
                                                              final URI type,
                                                              final String title,
                                                              final String detail,
                                                              final List<Map<String, String>> errors,
                                                              final WebRequest webRequest) {
        final ProblemDetail problemDetail = ProblemDetail.forStatus(httpStatus);
        problemDetail.setType(type);
        problemDetail.setTitle(title);
        problemDetail.setDetail(detail);
        problemDetail.setInstance(requestUri(webRequest));

        if (errors != null && !errors.isEmpty()) {
            problemDetail.setProperty("errors", errors);
        }

        return new ResponseEntity<>(problemDetail, httpStatus);
    }

    private URI requestUri(final WebRequest webRequest) {
        if (webRequest instanceof final ServletWebRequest servletWebRequest) {
            return URI.create(servletWebRequest.getRequest().getRequestURI());
        }

        return URI.create("/");
    }
}
