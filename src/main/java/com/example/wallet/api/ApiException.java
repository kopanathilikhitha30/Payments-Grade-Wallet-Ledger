package com.example.wallet.api;
import org.springframework.http.HttpStatus;
public class ApiException extends RuntimeException {
 private final String code; private final HttpStatus status;
 public ApiException(String code,String message,HttpStatus status){super(message);this.code=code;this.status=status;}
 public String code(){return code;} public HttpStatus status(){return status;}
 public static ApiException bad(String code,String message){return new ApiException(code,message,HttpStatus.BAD_REQUEST);}
 public static ApiException notFound(String code,String message){return new ApiException(code,message,HttpStatus.NOT_FOUND);}
}
