package com.example.wallet.api;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.dao.DuplicateKeyException;
import java.util.Map;
@RestControllerAdvice
public class GlobalExceptionHandler {
 @ExceptionHandler(ApiException.class)
 ResponseEntity<?> api(ApiException e){return ResponseEntity.status(e.status()).body(Map.of("code",e.code(),"message",e.getMessage()));}
 @ExceptionHandler(DuplicateKeyException.class)
 ResponseEntity<?> duplicate(Exception e){return ResponseEntity.status(409).body(Map.of("code","DUPLICATE_RESOURCE","message","A unique value already exists"));}
 @ExceptionHandler(Exception.class)
 ResponseEntity<?> other(Exception e){return ResponseEntity.internalServerError().body(Map.of("code","INTERNAL_ERROR","message","Unexpected server error"));}
}
