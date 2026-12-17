package com.example.wallet.api;
import com.example.wallet.service.WalletService;
import com.example.wallet.service.ReconciliationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController
public class WalletController {
 private final WalletService wallets; private final ReconciliationService reconciliation;
 @Value("${app.admin-token}") private String adminToken;
 public WalletController(WalletService wallets,ReconciliationService reconciliation){this.wallets=wallets;this.reconciliation=reconciliation;}
 private void checkAdmin(String token){if(!adminToken.equals(token)) throw new ApiException("UNAUTHORIZED","Invalid admin token",HttpStatus.UNAUTHORIZED);}
 @PostMapping("/users") @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Object> user(@Valid @RequestBody ApiDtos.CreateUser b){return wallets.createUser(b.name(),b.email(),b.phone());}
 @PostMapping("/users/{uid}/wallets") @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Object> wallet(@PathVariable long uid,@Valid @RequestBody ApiDtos.CreateWallet b){return wallets.createWallet(uid,b.name());}
 @GetMapping("/users/{uid}/wallets/{wid}/balance")
 public Map<String,Object> balance(@PathVariable long uid,@PathVariable long wid){return wallets.balance(uid,wid);}
 @PostMapping("/users/{uid}/wallets/{wid}/topup") @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Object> topup(@PathVariable long uid,@PathVariable long wid,@Valid @RequestBody ApiDtos.Money b){return wallets.move(uid,wallets.systemAccount("cash_in"),wid,b.amount(),"topup",b.note());}
 @PostMapping("/users/{uid}/wallets/{wid}/withdraw") @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Object> withdraw(@PathVariable long uid,@PathVariable long wid,@Valid @RequestBody ApiDtos.Money b){return wallets.move(uid,wid,wallets.systemAccount("cash_out"),b.amount(),"withdrawal",b.note());}
 @PostMapping("/users/{uid}/transfers") @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Object> transfer(@PathVariable long uid,@Valid @RequestBody ApiDtos.PeerTransfer b){return wallets.move(uid,b.fromWalletId(),b.toWalletId(),b.amount(),"peer_transfer",b.note());}
 @GetMapping("/users/{uid}/wallets/{wid}/statement")
 public Map<String,Object> statement(@PathVariable long uid,@PathVariable long wid,@RequestParam(defaultValue="20") int limit,@RequestParam(defaultValue="0") int offset){
  if(limit<1||limit>100||offset<0) throw ApiException.bad("INVALID_PAGE","limit must be 1..100 and offset >= 0");
  return wallets.statement(uid,wid,limit,offset);
 }
 @PostMapping("/admin/reconciliation/run")
 public Map<String,Object> reconcile(@RequestHeader("X-Admin-Token") String token){checkAdmin(token);return reconciliation.run();}
}
