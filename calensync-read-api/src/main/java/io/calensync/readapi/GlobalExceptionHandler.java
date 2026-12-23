package io.calensync.readapi;

import io.calensync.application.CalendarNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.time.DateTimeException;

/**
 * RFC 7807 ProblemDetail error responses for all REST endpoints.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(CalendarNotFoundException.class)
    public ProblemDetail handleNotFound(CalendarNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setType(URI.create("https://calensync.io/problems/calendar-not-found"));
        problem.setTitle("Calendar Not Found");
        return problem;
    }

    @ExceptionHandler({IllegalArgumentException.class, DateTimeException.class})
    public ProblemDetail handleBadRequest(RuntimeException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setType(URI.create("https://calensync.io/problems/invalid-request"));
        problem.setTitle("Invalid Request");
        return problem;
    }
}
