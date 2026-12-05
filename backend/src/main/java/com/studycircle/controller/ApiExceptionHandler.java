package com.studycircle.controller;
import org.springframework.http.*;import org.springframework.web.bind.annotation.*;import java.util.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
@RestControllerAdvice
public class ApiExceptionHandler {
 private static final Logger log=LoggerFactory.getLogger(ApiExceptionHandler.class);
 @ExceptionHandler(IllegalArgumentException.class) public ResponseEntity<?> bad(IllegalArgumentException e){return ResponseEntity.badRequest().body(Map.of("error",e.getMessage()));}
 @ExceptionHandler(MethodArgumentNotValidException.class) public ResponseEntity<?> validation(MethodArgumentNotValidException e){String message=e.getBindingResult().getFieldErrors().stream().findFirst().map(x->x.getDefaultMessage()).orElse("Invalid request");return ResponseEntity.badRequest().body(Map.of("error",message));}
 @ExceptionHandler(AccessDeniedException.class) public ResponseEntity<?> denied(AccessDeniedException e){return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error",e.getMessage()));}
 @ExceptionHandler(ResponseStatusException.class) public ResponseEntity<?> status(ResponseStatusException e){String message=e.getReason()==null?"Request failed":e.getReason();return ResponseEntity.status(e.getStatusCode()).body(Map.of("error",message));}
 @ExceptionHandler(DataIntegrityViolationException.class) public ResponseEntity<?> conflict(DataIntegrityViolationException e){log.warn("Request violates a database constraint",e);return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error","The requested change conflicts with existing data"));}
 @ExceptionHandler(Exception.class) public ResponseEntity<?> fail(Exception e){log.error("Unhandled API exception",e);return ResponseEntity.status(500).body(Map.of("error","Unexpected server error"));}
}
