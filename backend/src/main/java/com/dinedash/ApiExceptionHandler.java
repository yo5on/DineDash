package com.dinedash;

import java.util.stream.Collectors;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

// Runs before Spring's problem-details handler so our validation message wins.
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class ApiExceptionHandler {

    /** e.g. unknown counter id, or a duplicate email that slipped past the existence check under concurrency. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail conflict(DataIntegrityViolationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Request conflicts with existing data");
    }

    /** Lists every invalid field, e.g. "Password must be at least 8 characters. Enter a valid email address." */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(ApiExceptionHandler::describe)
                .distinct()
                .collect(Collectors.joining(". ", "", "."));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    // Custom messages read as full sentences; built-in ones ("must not be blank") need the field name in front.
    private static String describe(FieldError error) {
        String message = error.getDefaultMessage();
        return message != null && Character.isUpperCase(message.charAt(0)) ? message : error.getField() + " " + message;
    }
}
