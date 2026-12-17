package com.example.wallet.service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
@Service
public class ReconciliationService {
 private final JdbcTemplate jdbc;
 public ReconciliationService(JdbcTemplate jdbc){this.jdbc=jdbc;}
 @Transactional
 public Map<String,Object> run(){
  jdbc.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ");
  jdbc.queryForList("select job_name from job_locks where job_name='reconciliation' for update nowait");
  Long run=jdbc.queryForObject("insert into reconciliation_runs(status) values('running') returning id",Long.class);
  List<Map<String,Object>> problems=new ArrayList<>();
  check(problems,run,"transfer_balance","select transfer_id id,sum(amount) filter(where direction='debit') d,sum(amount) filter(where direction='credit') c from ledger_entries group by transfer_id having sum(amount) filter(where direction='debit')<>sum(amount) filter(where direction='credit')");
  check(problems,run,"stored_balance","select a.id,a.balance expected,coalesce(sum(case when l.direction='credit' then l.amount else -l.amount end),0) actual from accounts a left join ledger_entries l on l.account_id=a.id group by a.id,a.balance having a.balance<>coalesce(sum(case when l.direction='credit' then l.amount else -l.amount end),0)");
  check(problems,run,"overdraft","select a.id,0 expected,coalesce(sum(case when l.direction='credit' then l.amount else -l.amount end),0) actual from accounts a left join ledger_entries l on l.account_id=a.id where a.kind='user_wallet' group by a.id having coalesce(sum(case when l.direction='credit' then l.amount else -l.amount end),0)<0");
  check(problems,run,"orphan_transfer","select t.id,2 expected,count(l.id) actual from transfers t left join ledger_entries l on l.transfer_id=t.id where t.status='completed' group by t.id having count(l.id)<2");
  check(problems,run,"orphan_entry","select l.id,'transfer' expected,'missing' actual from ledger_entries l left join transfers t on t.id=l.transfer_id where t.id is null");
  Map<String,Object> sums=jdbc.queryForMap("select coalesce(sum(amount) filter(where direction='debit'),0) debit,coalesce(sum(amount) filter(where direction='credit'),0) credit from ledger_entries");
  if(!sums.get("debit").equals(sums.get("credit"))) saveProblem(run,"books_balance",null,sums.get("debit"),sums.get("credit"),problems);
  String status=problems.isEmpty()?"passed":"mismatches_found";
  jdbc.update("update reconciliation_runs set ended_at=now(),status=?,checks_run=6,problem_count=? where id=?",status,problems.size(),run);
  return Map.of("run_id",run,"status",status,"checks_run",6,"problem_count",problems.size(),"problems",problems);
 }
 private void check(List<Map<String,Object>> out,long run,String name,String sql){
  for(var r:jdbc.queryForList(sql)) saveProblem(run,name,((Number)r.get("id")).longValue(),r.get("expected"),r.get("actual"),out);
 }
 private void saveProblem(long run,String name,Long id,Object expected,Object actual,List<Map<String,Object>> out){
  jdbc.update("insert into reconciliation_problems(run_id,check_name,entity_id,expected,actual) values(?,?,?,?,?)",run,name,id,String.valueOf(expected),String.valueOf(actual));
  out.add(Map.of("check",name,"entity_id",id==null?0:id,"expected",String.valueOf(expected),"actual",String.valueOf(actual)));
 }
}
