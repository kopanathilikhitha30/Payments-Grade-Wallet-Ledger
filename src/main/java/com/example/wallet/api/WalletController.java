
package com.example.wallet.api;

import com.example.wallet.service.IdempotencyService;
import com.example.wallet.service.ReconciliationService;
import com.example.wallet.service.WalletService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
public class WalletController {

 private final WalletService wallets;
 private final ReconciliationService reconciliation;
 private final IdempotencyService idempotency;

 @Value("${app.admin-token}")
 private String adminToken;

 public WalletController(
         WalletService wallets,
         ReconciliationService reconciliation,
         IdempotencyService idempotency) {
  this.wallets = wallets;
  this.reconciliation = reconciliation;
  this.idempotency = idempotency;
 }

 private void checkAdmin(String token) {
  if (!adminToken.equals(token)) {
   throw new ApiException(
           "UNAUTHORIZED",
           "Invalid admin token",
           HttpStatus.UNAUTHORIZED);
  }
 }

 @PostMapping("/users")
 @ResponseStatus(HttpStatus.CREATED)
 public Map<String, Object> user(
         @RequestHeader("Idempotency-Key") String key,
         @Valid @RequestBody ApiDtos.CreateUser body) {

  return idempotency.execute(
          0L, key, body,
          () -> wallets.createUser(
                  body.name(), body.email(), body.phone()));
 }

 @PostMapping("/users/{uid}/wallets")
 @ResponseStatus(HttpStatus.CREATED)
 public Map<String, Object> wallet(
         @PathVariable long uid,
         @RequestHeader("Idempotency-Key") String key,
         @Valid @RequestBody ApiDtos.CreateWallet body) {

  return idempotency.execute(
          uid, key, body,
          () -> wallets.createWallet(uid, body.name()));
 }

 @GetMapping("/users/{uid}/wallets/{wid}/balance")
 public Map<String, Object> balance(
         @PathVariable long uid,
         @PathVariable long wid) {
  return wallets.balance(uid, wid);
 }

 @PostMapping("/users/{uid}/wallets/{wid}/topup")
 @ResponseStatus(HttpStatus.CREATED)
 public Map<String, Object> topup(
         @PathVariable long uid,
         @PathVariable long wid,
         @RequestHeader("Idempotency-Key") String key,
         @Valid @RequestBody ApiDtos.Money body) {

  return idempotency.execute(
          uid, key, body,
          () -> wallets.move(
                  uid,
                  wallets.systemAccount("cash_in"),
                  wid,
                  body.amount(),
                  "topup",
                  body.note()));
 }

 @PostMapping("/users/{uid}/wallets/{wid}/withdraw")
 @ResponseStatus(HttpStatus.CREATED)
 public Map<String, Object> withdraw(
         @PathVariable long uid,
         @PathVariable long wid,
         @RequestHeader("Idempotency-Key") String key,
         @Valid @RequestBody ApiDtos.Money body) {

  return idempotency.execute(
          uid, key, body,
          () -> wallets.move(
                  uid,
                  wid,
                  wallets.systemAccount("cash_out"),
                  body.amount(),
                  "withdrawal",
                  body.note()));
 }

 @PostMapping("/users/{uid}/transfers")
 @ResponseStatus(HttpStatus.CREATED)
 public Map<String, Object> transfer(
         @PathVariable long uid,
         @RequestHeader("Idempotency-Key") String key,
         @Valid @RequestBody ApiDtos.PeerTransfer body) {

  return idempotency.execute(
          uid, key, body,
          () -> wallets.move(
                  uid,
                  body.fromWalletId(),
                  body.toWalletId(),
                  body.amount(),
                  "peer_transfer",
                  body.note()));
 }

 @GetMapping("/users/{uid}/wallets/{wid}/statement")
 public Map<String, Object> statement(
         @PathVariable long uid,
         @PathVariable long wid,
         @RequestParam(defaultValue = "20") int limit,
         @RequestParam(defaultValue = "0") int offset) {

  if (limit < 1 || limit > 100 || offset < 0) {
   throw ApiException.bad(
           "INVALID_PAGE",
           "limit must be 1..100 and offset >= 0");
  }

  return wallets.statement(uid, wid, limit, offset);
 }

 @PostMapping("/admin/reconciliation/run")
 public Map<String, Object> reconcile(
         @RequestHeader("X-Admin-Token") String token) {

  checkAdmin(token);
  return reconciliation.run();
 }


 @PostMapping("/admin/transfers/{transferId}/release")
 public Map<String, Object> releaseTransfer(
         @PathVariable long transferId,
         @RequestHeader("X-Admin-Token") String token) {

  checkAdmin(token);
  return wallets.releaseTransfer(transferId);
 }

 @PostMapping("/admin/transfers/{transferId}/reject")
 public Map<String, Object> rejectTransfer(
         @PathVariable long transferId,
         @RequestHeader("X-Admin-Token") String token) {

  checkAdmin(token);
  return wallets.rejectTransfer(transferId);
 }

}
