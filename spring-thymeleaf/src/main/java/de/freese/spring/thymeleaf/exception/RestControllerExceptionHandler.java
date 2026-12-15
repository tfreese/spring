package de.freese.spring.thymeleaf.exception;

import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * @author Thomas Freese
 * @since 03.09.2018
 */
// @Order(Ordered.HIGHEST_PRECEDENCE)
@ControllerAdvice(annotations = RestController.class)
// @ControllerAdvice
// @RestControllerAdvice
// @Controller
public class RestControllerExceptionHandler extends ResponseEntityExceptionHandler {
    private static final int KEEP_N_STACKTRACES = 10;

    protected static Exception getException(final HttpServletRequest request) {
        return (Exception) request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
    }

    protected static Exception getException(final WebRequest request) {
        final HttpServletRequest httpServletRequest = getHttpServletRequest(request);

        return getException(httpServletRequest);
    }

    protected static HttpServletRequest getHttpServletRequest(final WebRequest request) {
        return (HttpServletRequest) ((ServletWebRequest) request).getNativeRequest();
    }

    protected static String getPath(final HttpServletRequest request) {
        return request.getRequestURL().toString();
    }

    protected static String getPath(final WebRequest request) {
        final HttpServletRequest httpServletRequest = getHttpServletRequest(request);

        return getPath(httpServletRequest);
    }

    protected static HttpStatus getStatus(final HttpServletRequest request) {
        final Integer statusCode = (Integer) request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);

        if (statusCode == null) {
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }

        try {
            return HttpStatus.valueOf(statusCode);
        }
        catch (Exception _) {
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }
    }

    protected static HttpStatus getStatus(final WebRequest request) {
        final HttpServletRequest httpServletRequest = getHttpServletRequest(request);

        return getStatus(httpServletRequest);
    }

    private static StringBuilder getDetail(final Throwable ex) {
        //        StringWriter sw = new StringWriter();
        //
        //        try (PrintWriter pw = new PrintWriter(sw, false)) {
        //            pw.println(ex);
        //            ex.printStackTrace(pw);
        //        }
        //
        //        return sw.toString();

        final StringBuilder sb = new StringBuilder();
        sb.append(ex.getClass().getSimpleName()).append(": ").append(ex.getMessage());

        // Keep N Elements.
        final StackTraceElement[] stackTraceElements = ex.getStackTrace();

        Stream.of(stackTraceElements)
                .limit(KEEP_N_STACKTRACES)
                .map(StackTraceElement::toString)
                .forEach(element -> sb.append("\tat ").append(element));

        if (KEEP_N_STACKTRACES < stackTraceElements.length) {
            sb.append("\t...");
        }

        return sb;
    }

    public RestControllerExceptionHandler() {
        super();
    }

    protected ResponseEntity<ProblemDetail> buildResponseEntity(final Throwable ex, final WebRequest request, final String title, final HttpStatus httpStatus) {
        logger.error(ex.getLocalizedMessage());

        final ProblemDetail problemDetail = ProblemDetail.forStatus(httpStatus);
        problemDetail.setTitle(ex.getMessage());
        problemDetail.setDetail(getDetail(ex).toString());
        problemDetail.setStatus(httpStatus);
        // problemDetail.setType(URI.create(request.getContextPath()));

        return new ResponseEntity<>(problemDetail, httpStatus);
    }

    @ExceptionHandler(value = AccessDeniedException.class)
    protected ResponseEntity<ProblemDetail> handleAccessDeniedException(final AccessDeniedException ex, final WebRequest request) {
        return buildResponseEntity(ex, request, "Access Denied", HttpStatus.FORBIDDEN);
    }

    /**
     * Handles jakarta.validation.ConstraintViolationException. Thrown when @Validated fails.
     */
    @ExceptionHandler(ConstraintViolationException.class)
    protected ResponseEntity<ProblemDetail> handleConstraintViolation(final ConstraintViolationException ex, final WebRequest request) {
        final String message = ex.getConstraintViolations().stream().map(ConstraintViolation::toString).collect(Collectors.joining(","));

        return buildResponseEntity(ex, request, message, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(Throwable.class)
    protected ResponseEntity<ProblemDetail> handleGenericException(final Throwable ex, final WebRequest request) {
        ResponseEntity<ProblemDetail> responseEntity = null;

        try {
            if (ex instanceof final Exception e) {
                responseEntity = (ResponseEntity) handleException(e, request);
            }
        }
        catch (Exception _) {
            // Empty
        }

        if (responseEntity == null) {
            responseEntity = buildResponseEntity(ex, request, "Unhandled Exception: " + ex.getClass().getSimpleName(), HttpStatus.INTERNAL_SERVER_ERROR);
        }

        return responseEntity;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    protected ResponseEntity<ProblemDetail> handleMethodArgumentTypeMismatch(final MethodArgumentTypeMismatchException ex, final WebRequest request) {
        final String message = "The parameter '%s' of value '%s' could not be converted to type '%s'".formatted(
                ex.getName(),
                ex.getValue(),
                Optional.ofNullable(ex.getRequiredType()).map(Class::getSimpleName).orElse("unknown")
        );

        return buildResponseEntity(ex, request, message, HttpStatus.BAD_REQUEST);
    }
}
