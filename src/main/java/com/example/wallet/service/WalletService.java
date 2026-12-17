package com.example.wallet.service;
import com.example.wallet.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
@Service
public class WalletService {
 private final JdbcTemplate jdbc;
 public WalletService(JdbcTemplate jdbc){this.jdbc=jdbc;}

// @Transactional
// public Map<String,Object> createUser(String name,String email,String phone){
//  Long id=jdbc.queryForObject("insert into users(name,email,phone) values(?,?,?) returning id",Long.class,name,email,phone);
//  jdbc.update("insert into accounts(kind,name) values ('cash_in','cash_in'),('cash_out','cash_out'),('fee_revenue','fee_revenue') on conflict do nothing");
//  return Map.of("user_id",id,"name",name);
// }

 @Transactional
 public Map<String, Object> createUser(String name, String email, String phone) {

  Long id = jdbc.queryForObject(
          "INSERT INTO users(name, email, phone) VALUES (?, ?, ?) RETURNING id",
          Long.class,
          name, email, phone
  );

  jdbc.update("""
        INSERT INTO accounts(user_id, kind, name)
        VALUES
            (NULL, 'cash_in', 'cash_in'),
            (NULL, 'cash_out', 'cash_out'),
            (NULL, 'fee_revenue', 'fee_revenue')
        ON CONFLICT (kind) WHERE user_id IS NULL DO NOTHING
        """);

  return Map.of(
          "user_id", id,
          "name", name
  );
 }

 @Transactional
 public Map<String,Object> createWallet(long uid,String name){
  Long id=jdbc.queryForObject("insert into accounts(user_id,kind,name) values(?,'user_wallet',?) returning id",Long.class,uid,name);
  return Map.of("wallet_id",id,"currency","INR","balance",0);
 }
 public long systemAccount(String kind){
  return jdbc.queryForObject("select id from accounts where kind=? order by id limit 1",Long.class,kind);
 }
 private Map<Long,Map<String,Object>> lockAccounts(long... ids){
  long[] sorted=Arrays.stream(ids).distinct().sorted().toArray();
  Map<Long,Map<String,Object>> out=new HashMap<>();
  for(long id:sorted){
   var rows=jdbc.queryForList("select id,kind,user_id,balance from accounts where id=? for update",id);
   if(rows.isEmpty()) throw ApiException.notFound("ACCOUNT_NOT_FOUND","Account not found");
   out.put(id,rows.get(0));
  }
  return out;
 }
 @Transactional
 public Map<String,Object> move(long uid,long src,long dst,long amount,String type,String note){
  if(amount<=0) throw ApiException.bad("INVALID_AMOUNT","Amount must be positive paise");
  var a=lockAccounts(src,dst); var s=a.get(src);
  if("user_wallet".equals(s.get("kind")) && ((Number)s.get("user_id")).longValue()!=uid)
   throw new ApiException("FORBIDDEN","Wallet does not belong to caller",HttpStatus.FORBIDDEN);
  if("user_wallet".equals(s.get("kind")) && ((Number)s.get("balance")).longValue()<amount)
   throw ApiException.bad("INSUFFICIENT_FUNDS","Insufficient funds");
  List<Map<String,Object>> rules=jdbc.queryForList("select rule_name,threshold,action from risk_rules where enabled=true");
  List<String> flags=new ArrayList<>(); boolean hold=false;
  for(var r:rules){
   String rule=(String)r.get("rule_name"); long threshold=((Number)r.get("threshold")).longValue(); boolean hit=false;
   if(rule.equals("large_amount")) hit=amount>threshold;
   if(rule.equals("velocity_10m")){
    Integer count=jdbc.queryForObject("select count(*) from transfers where source_account_id=? and created_at>now()-interval '10 minutes' and status in ('held','completed')",Integer.class,src);
    hit=count!=null && count>=threshold;
   }
   if(rule.equals("new_recipient_large")){
    Integer count=jdbc.queryForObject("select count(*) from transfers where source_account_id=? and dest_account_id=? and status='completed'",Integer.class,src,dst);
    hit=(count==null || count==0) && amount>threshold;
   }
   if(hit){flags.add(rule); hold |= "hold".equals(r.get("action"));}
  }
  String status=hold?"held":"completed";
  Long tid=jdbc.queryForObject("insert into transfers(type,status,amount,source_account_id,dest_account_id,note,completed_at) values(?,?,?,?,?,?,case when ?='completed' then now() end) returning id",
    Long.class,type,status,amount,src,dst,note,status);
  for(String flag:flags) jdbc.update("insert into risk_flags(transfer_id,rule_name,label,explanation) values(?,?,'review',?) on conflict do nothing",tid,flag,"Flagged by "+flag);
  if(!hold) post(tid,src,dst,amount);
  return Map.of("transfer_id",tid,"status",status,"amount",amount,"currency","INR","flags",flags);
 }

 private void setAuditContext(String actor, String reason) {
  jdbc.queryForObject(
          "SELECT set_config('app.actor', ?, true)",
          String.class,
          actor
  );

  jdbc.queryForObject(
          "SELECT set_config('app.reason', ?, true)",
          String.class,
          reason
  );
 }

 @Transactional
 public Map<String, Object> releaseTransfer(long transferId) {

  var rows = jdbc.queryForList("""
            SELECT id, status, amount, source_account_id, dest_account_id
            FROM transfers
            WHERE id = ?
            FOR UPDATE
            """, transferId);

  if (rows.isEmpty()) {
   throw ApiException.notFound(
           "TRANSFER_NOT_FOUND",
           "Transfer not found"
   );
  }

  var transfer = rows.get(0);

  if (!"held".equals(transfer.get("status"))) {
   throw new ApiException(
           "INVALID_TRANSFER_STATUS",
           "Only held transfers can be released",
           HttpStatus.CONFLICT
   );
  }

  long amount = ((Number) transfer.get("amount")).longValue();
  long sourceId = ((Number) transfer.get("source_account_id")).longValue();
  long destinationId = ((Number) transfer.get("dest_account_id")).longValue();

  var accounts = lockAccounts(sourceId, destinationId);
  var source = accounts.get(sourceId);

  if ("user_wallet".equals(source.get("kind"))
          && ((Number) source.get("balance")).longValue() < amount) {
   throw new ApiException(
           "HELD_TRANSFER_NO_LONGER_FUNDED",
           "Source wallet no longer has sufficient funds",
           HttpStatus.CONFLICT
   );
  }

  setAuditContext("admin", "Held transfer approved");

  post(transferId, sourceId, destinationId, amount);

  jdbc.update("""
            UPDATE transfers
            SET status = 'completed',
                completed_at = now()
            WHERE id = ?
            """, transferId);

  return Map.of(
          "transfer_id", transferId,
          "status", "completed",
          "amount", amount,
          "message", "Held transfer released successfully"
  );
 }

 @Transactional
 public Map<String, Object> rejectTransfer(long transferId) {

  var rows = jdbc.queryForList("""
            SELECT id, status, amount
            FROM transfers
            WHERE id = ?
            FOR UPDATE
            """, transferId);

  if (rows.isEmpty()) {
   throw ApiException.notFound(
           "TRANSFER_NOT_FOUND",
           "Transfer not found"
   );
  }

  var transfer = rows.get(0);

  if (!"held".equals(transfer.get("status"))) {
   throw new ApiException(
           "INVALID_TRANSFER_STATUS",
           "Only held transfers can be rejected",
           HttpStatus.CONFLICT
   );
  }

  setAuditContext("admin", "Held transfer rejected");

  jdbc.update("""
            UPDATE transfers
            SET status = 'rejected'
            WHERE id = ?
            """, transferId);

  return Map.of(
          "transfer_id", transferId,
          "status", "rejected",
          "message", "Held transfer rejected successfully"
  );
 }
 private void post(long tid,long src,long dst,long amount){
  jdbc.update("insert into ledger_entries(transfer_id,account_id,direction,amount) values(?,?,'debit',?),(?,?,'credit',?)",tid,src,amount,tid,dst,amount);
  jdbc.update("update accounts set balance=balance-? where id=?",amount,src);
  jdbc.update("update accounts set balance=balance+? where id=?",amount,dst);
 }
 @Transactional(readOnly=true)
 public Map<String,Object> balance(long uid,long wid){
  var r=jdbc.queryForList("select id,balance,currency from accounts where id=? and user_id=? and kind='user_wallet'",wid,uid);
  if(r.isEmpty()) throw ApiException.notFound("WALLET_NOT_FOUND","Wallet not found");
  return r.get(0);
 }
 @Transactional(readOnly=true)
 public Map<String,Object> statement(long uid,long wid,int limit,int offset){
  Integer exists=jdbc.queryForObject("select count(*) from accounts where id=? and user_id=?",Integer.class,wid,uid);
  if(exists==null||exists==0) throw ApiException.notFound("WALLET_NOT_FOUND","Wallet not found");
  var rows=jdbc.queryForList("select l.id,l.transfer_id,l.direction,l.amount,l.created_at,t.type,t.note from ledger_entries l join transfers t on t.id=l.transfer_id where l.account_id=? order by l.created_at desc,l.id desc limit ? offset ?",wid,limit,offset);
  return Map.of("entries",rows,"limit",limit,"offset",offset);
 }
}
