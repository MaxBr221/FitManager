package com.fitmanager.common.exception;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.net.URI;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final Comparator<ValidationError> VALIDATION_ERROR_ORDER =
            Comparator.comparing(ValidationError::field).thenComparing(ValidationError::message);

    record ValidationError(String field, String message) {}

    @ExceptionHandler(DomainException.class)
    ProblemDetail handleDomainException(DomainException ex, WebRequest request) {
        return createProblemDetail(ex.getStatus(), ex.getTitle(), ex.getMessage(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleAccessDeniedException(AccessDeniedException ex, WebRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw ex;
        }
        return ProblemDetailSupport.accessDenied(extractRequestUri(request), Instant.now());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        Stream<ValidationError> errors =
                Stream.concat(
                        ex.getBindingResult().getFieldErrors().stream()
                                .map(
                                        error ->
                                                new ValidationError(
                                                        error.getField(),
                                                        safeMessage(error.getDefaultMessage()))),
                        ex.getBindingResult().getGlobalErrors().stream()
                                .map(
                                        error ->
                                                new ValidationError(
                                                        error.getObjectName(),
                                                        safeMessage(error.getDefaultMessage()))));

        ProblemDetail problem = createValidationProblemDetail(errors, request);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        Stream<ValidationError> errors =
                ex.getParameterValidationResults().stream()
                        .flatMap(this::toValidationErrors);

        ProblemDetail problem = createValidationProblemDetail(errors, request);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail handleConstraintViolation(
            ConstraintViolationException ex, WebRequest request) {
        Stream<ValidationError> errors =
                ex.getConstraintViolations().stream()
                        .map(
                                violation ->
                                        new ValidationError(
                                                extractLeafField(violation.getPropertyPath()),
                                                safeMessage(violation.getMessage())));

        return createValidationProblemDetail(errors, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        ProblemDetail problem =
                createProblemDetail(
                        HttpStatus.BAD_REQUEST,
                        "Requisição inválida",
                        "Corpo da requisição ausente ou em formato JSON inválido.",
                        request);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        String paramName =
                (ex instanceof MethodArgumentTypeMismatchException mismatch)
                        ? mismatch.getName()
                        : ex.getPropertyName();
        String detail =
                (paramName != null && !paramName.isBlank())
                        ? "Parâmetro '" + paramName + "' com valor inválido."
                        : "Parâmetro com valor inválido.";

        ProblemDetail problem =
                createProblemDetail(HttpStatus.BAD_REQUEST, "Parâmetro inválido", detail, request);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpectedException(Exception ex, WebRequest request) {
        log.error("Erro interno inesperado ao processar requisição", ex);
        return createProblemDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Erro interno do servidor",
                "Ocorreu um erro interno inesperado.",
                request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem) {
            enrichProblemDetail(problem, request);
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private Stream<ValidationError> toValidationErrors(ParameterValidationResult result) {
        if (result instanceof ParameterErrors parameterErrors) {
            return parameterErrors.getFieldErrors().stream()
                    .map(
                            error ->
                                    new ValidationError(
                                            error.getField(),
                                            safeMessage(error.getDefaultMessage())));
        }
        String fallbackParam = result.getMethodParameter().getParameterName();
        String paramName = fallbackParam != null ? fallbackParam : "";
        return result.getResolvableErrors().stream()
                .map(error -> new ValidationError(resolveFieldName(error, paramName), safeMessage(error.getDefaultMessage())));
    }

    private String resolveFieldName(MessageSourceResolvable error, String fallbackParam) {
        if (error instanceof FieldError fieldError) {
            return fieldError.getField();
        }
        return fallbackParam;
    }

    private ProblemDetail createValidationProblemDetail(
            Stream<ValidationError> errors, WebRequest request) {
        List<ValidationError> sortedErrors = errors.sorted(VALIDATION_ERROR_ORDER).toList();
        ProblemDetail problem =
                createProblemDetail(
                        HttpStatus.BAD_REQUEST,
                        "Erro de validação",
                        "Um ou mais campos estão inválidos.",
                        request);
        problem.setProperty("errors", sortedErrors);
        return problem;
    }

    private ProblemDetail createProblemDetail(
            HttpStatusCode status, String title, String detail, WebRequest request) {
        return ProblemDetailSupport.create(
                status, title, detail, extractRequestUri(request), Instant.now());
    }

    private void enrichProblemDetail(ProblemDetail problem, WebRequest request) {
        ProblemDetailSupport.enrich(problem, extractRequestUri(request), Instant.now());
    }

    private URI extractRequestUri(WebRequest request) {
        if (request instanceof ServletWebRequest servletWebRequest) {
            return URI.create(servletWebRequest.getRequest().getRequestURI());
        }
        return null;
    }

    private String extractLeafField(Path propertyPath) {
        String leaf = "";
        for (Path.Node node : propertyPath) {
            if (node.getName() != null) {
                leaf = node.getName();
            }
        }
        return leaf;
    }

    private String safeMessage(String message) {
        return (message != null && !message.isBlank()) ? message : "Valor inválido.";
    }
}
