
package com.example.wallet.service;

import com.example.wallet.api.ApiException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class IdempotencyService {

 private final JdbcTemplate jdbc;
 private final ObjectMapper mapper;

 public IdempotencyService(JdbcTemplate jdbc, ObjectMapper mapper) {
  this.jdbc = jdbc;
  this.mapper = mapper;
 }

 private String hash(Object body) {
  try {
   byte[] bytes = mapper.writeValueAsBytes(body);
   byte[] digest = MessageDigest.getInstance("SHA-256")
           .digest(bytes);
   return HexFormat.of().formatHex(digest);
  } catch (Exception e) {
   throw new IllegalStateException("Unable to hash request", e);
  }
 }

 @Transactional
 public Map<String, Object> execute(
         long ownerId,
         String key,
         Object request,
         Supplier<Map<String, Object>> operation) {

  if (key == null || key.isBlank()) {
   throw ApiException.bad(
           "IDEMPOTENCY_KEY_REQUIRED",
           "Idempotency-Key header is required");
  }

  UUID uuid;
  try {
   uuid = UUID.fromString(key);
  } catch (IllegalArgumentException e) {
   throw ApiException.bad(
           "INVALID_IDEMPOTENCY_KEY",
           "Idempotency-Key must be a valid UUID");
  }

  String requestHash = hash(request);

  int inserted = jdbc.update("""
                INSERT INTO idempotency_keys
                    (owner_id, idempotency_key, request_hash)
                VALUES (?, ?, ?)
                ON CONFLICT (owner_id, idempotency_key)
                DO NOTHING
                """, ownerId, uuid, requestHash);

  if (inserted == 0) {

   var existing = jdbc.queryForList("""
                    SELECT request_hash, response_status,
                           COALESCE(response_body_text, response_body::text)
                           AS response_body
                    FROM idempotency_keys
                    WHERE owner_id = ?
                      AND idempotency_key = ?
                    FOR UPDATE
                    """, ownerId, uuid);

   if (existing.isEmpty()) {
    throw new IllegalStateException(
            "Idempotency record disappeared");
   }

   Map<String, Object> row = existing.get(0);

   String savedHash = (String) row.get("request_hash");

   if (!requestHash.equals(savedHash)) {
    throw new ApiException(
            "IDEMPOTENCY_KEY_REUSED",
            "This idempotency key was used with a different request",
            HttpStatus.UNPROCESSABLE_ENTITY);
   }

   Object savedBody = row.get("response_body");

   if (savedBody == null) {
    throw new ApiException(
            "IDEMPOTENCY_IN_PROGRESS",
            "The original request has no completed response",
            HttpStatus.CONFLICT);
   }

   try {
    return mapper.readValue(
            savedBody.toString(),
            new TypeReference<Map<String, Object>>() {});
   } catch (Exception e) {
    throw new IllegalStateException(
            "Unable to replay saved response", e);
   }
  }

  // Execute the actual operation in the same transaction.
  Map<String, Object> response = operation.get();

  try {
   String json = mapper.writeValueAsString(response);

   jdbc.update("""
                    UPDATE idempotency_keys
                    SET response_status = 201,
                        response_body = ?::jsonb,
                        response_body_text = ?
                    WHERE owner_id = ?
                      AND idempotency_key = ?
                    """, json, json, ownerId, uuid);

  } catch (Exception e) {
   throw new IllegalStateException(
           "Unable to save idempotency response", e);
  }

  return response;
 }
}
