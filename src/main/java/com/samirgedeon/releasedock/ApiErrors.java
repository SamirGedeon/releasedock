package com.samirgedeon.releasedock;

import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiErrors {
  @ExceptionHandler(Domain.Error.class)
  ResponseEntity<?> domain(Domain.Error error) {
    return ResponseEntity.status(error.status).body(Map.of("message", error.getMessage()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<?> validation(MethodArgumentNotValidException error) {
    var field = error.getBindingResult().getFieldErrors().getFirst();
    return ResponseEntity.badRequest()
        .body(Map.of("message", field.getField() + ": " + field.getDefaultMessage()));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<?> json() {
    return ResponseEntity.badRequest()
        .body(Map.of("message", "Invalid JSON or unknown input field."));
  }

  @ExceptionHandler(DuplicateKeyException.class)
  ResponseEntity<?> duplicate() {
    return ResponseEntity.status(409)
        .body(Map.of("message", "This email or release version already exists."));
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<?> credentials() {
    return ResponseEntity.status(401).body(Map.of("message", "Invalid email or password."));
  }
}
