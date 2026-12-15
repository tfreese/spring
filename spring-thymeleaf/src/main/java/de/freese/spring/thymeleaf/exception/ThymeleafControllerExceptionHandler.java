package de.freese.spring.thymeleaf.exception;

import java.util.Objects;

import jakarta.validation.ConstraintViolationException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import de.freese.spring.thymeleaf.ThymeleafController;

/**
 * @author Thomas Freese
 * @since 05.09.2018
 */
@ControllerAdvice(annotations = ThymeleafController.class)
// @RestControllerAdvice
public class ThymeleafControllerExceptionHandler {
    private final String errorPage;
    private final RestControllerExceptionHandler exceptionHandler;

    public ThymeleafControllerExceptionHandler(final RestControllerExceptionHandler exceptionHandler, @Value("${server.error.path:${error.path:/error}}") final String errorPage) {
        super();

        this.exceptionHandler = Objects.requireNonNull(exceptionHandler, "exceptionHandler required");
        this.errorPage = errorPage;
    }

    @ExceptionHandler(value = AccessDeniedException.class)
    protected String handleAccessDeniedException(final Model model, final AccessDeniedException ex, final WebRequest request) {
        final ResponseEntity<ProblemDetail> responseEntity = exceptionHandler.handleAccessDeniedException(ex, request);

        model.addAttribute("apiError", responseEntity.getBody());

        return errorPage;
    }

    // @ExceptionHandler(DataIntegrityViolationException.class)
    // protected String handleDataIntegrityViolation(final Model model, final DataIntegrityViolationException ex, final WebRequest request) {
    // ResponseEntity<ProblemDetail> responseEntity = null;
    //
    // if (ex.getCause() instanceof ConstraintViolationException) {
    // responseEntity = exceptionHandler.handleDataIntegrityViolation(ex, request);
    // }
    // else {
    // responseEntity = exceptionHandler.handleGenericException(ex, request);
    // }
    //
    // model.addAttribute("apiError", responseEntity.getBody());
    //
    // return errorPage;
    // }

    // @ExceptionHandler(jakarta.persistence.EntityNotFoundException.class)
    // protected String handleEntityNotFound(final Model model, final EntityNotFoundException ex, final WebRequest request) {
    // final ResponseEntity<Object> responseEntity = exceptionHandler.handleEntityNotFound(ex, request);
    //
    // model.addAttribute("apiError", responseEntity.getBody());
    //
    // return errorPage;
    // }

    @ExceptionHandler(ConstraintViolationException.class)
    protected String handleConstraintViolation(final Model model, final ConstraintViolationException ex, final WebRequest request) {
        final ResponseEntity<ProblemDetail> responseEntity = exceptionHandler.handleConstraintViolation(ex, request);

        model.addAttribute("apiError", responseEntity.getBody());

        return errorPage;
    }

    @ExceptionHandler(Throwable.class)
    protected String handleGenericException(final Model model, final Throwable ex, final WebRequest request) {
        final ResponseEntity<ProblemDetail> responseEntity = exceptionHandler.handleGenericException(ex, request);

        model.addAttribute("apiError", responseEntity.getBody());

        return errorPage;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    protected String handleMethodArgumentTypeMismatch(final Model model, final MethodArgumentTypeMismatchException ex, final WebRequest request) {
        final ResponseEntity<ProblemDetail> responseEntity = exceptionHandler.handleMethodArgumentTypeMismatch(ex, request);

        model.addAttribute("apiError", responseEntity.getBody());

        return errorPage;
    }
}
