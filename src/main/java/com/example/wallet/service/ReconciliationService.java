
package com.example.wallet.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class ReconciliationService {

 private final JdbcTemplate jdbc;

 public ReconciliationService(JdbcTemplate jdbc) {
  this.jdbc = jdbc;
 }

 @Transactional
 public Map<String, Object> run() {

  jdbc.execute("SET TRANSACTION ISOLATION LEVEL REPEATABLE READ");

  jdbc.queryForList("""
                SELECT job_name
                FROM job_locks
                WHERE job_name = 'reconciliation'
                FOR UPDATE NOWAIT
                """);

  Long run = jdbc.queryForObject("""
                INSERT INTO reconciliation_runs(status)
                VALUES ('running')
                RETURNING id
                """, Long.class);

  List<Map<String, Object>> problems = new ArrayList<>();

  // 1. Transfers with exactly two entries but unequal debit/credit.
  check(problems, run, "transfer_balance", """
                SELECT transfer_id AS id,
                       SUM(amount) FILTER (WHERE direction = 'debit') AS expected,
                       SUM(amount) FILTER (WHERE direction = 'credit') AS actual
                FROM ledger_entries
                GROUP BY transfer_id
                HAVING COUNT(*) = 2
                   AND SUM(amount) FILTER (WHERE direction = 'debit')
                       <> SUM(amount) FILTER (WHERE direction = 'credit')
                """);

  // 2. Identify completed transfers with missing or extra entries,
  // or an unequal debit/credit total.
  String badTransfers = """
                SELECT t.id
                FROM transfers t
                LEFT JOIN ledger_entries l ON l.transfer_id = t.id
                WHERE t.status = 'completed'
                GROUP BY t.id
                HAVING COUNT(l.id) <> 2
                    OR COALESCE(SUM(l.amount)
                        FILTER (WHERE l.direction = 'debit'), 0)
                       <> COALESCE(SUM(l.amount)
                        FILTER (WHERE l.direction = 'credit'), 0)
                """;

  check(problems, run, "stored_balance", """
                SELECT a.id,
                       a.balance AS expected,
                       COALESCE(SUM(
                           CASE WHEN l.direction = 'credit'
                                THEN l.amount ELSE -l.amount END
                       ), 0) AS actual
                FROM accounts a
                LEFT JOIN ledger_entries l ON l.account_id = a.id
                GROUP BY a.id, a.balance
                HAVING a.balance <> COALESCE(SUM(
                    CASE WHEN l.direction = 'credit'
                         THEN l.amount ELSE -l.amount END
                ), 0)
                AND NOT EXISTS (
                    SELECT 1
                    FROM transfers t
                    WHERE t.status = 'completed'
                      AND (t.source_account_id = a.id
                           OR t.dest_account_id = a.id)
                      AND t.id IN (
                          """ + badTransfers + """
                      )
                )
                """);

  // 3. Overdraft check.
  check(problems, run, "overdraft", """
                SELECT a.id,
                       0 AS expected,
                       COALESCE(SUM(
                           CASE WHEN l.direction = 'credit'
                                THEN l.amount ELSE -l.amount END
                       ), 0) AS actual
                FROM accounts a
                LEFT JOIN ledger_entries l ON l.account_id = a.id
                WHERE a.kind = 'user_wallet'
                GROUP BY a.id
                HAVING COALESCE(SUM(
                    CASE WHEN l.direction = 'credit'
                         THEN l.amount ELSE -l.amount END
                ), 0) < 0
                """);

  // 4. Completed transfers must have exactly two entries.
  check(problems, run, "orphan_transfer", """
                SELECT t.id,
                       2 AS expected,
                       COUNT(l.id) AS actual
                FROM transfers t
                LEFT JOIN ledger_entries l ON l.transfer_id = t.id
                WHERE t.status = 'completed'
                GROUP BY t.id
                HAVING COUNT(l.id) <> 2
                """);

  // 5. Ledger entries must reference an existing transfer.
  check(problems, run, "orphan_entry", """
                SELECT l.id,
                       'transfer' AS expected,
                       'missing' AS actual
                FROM ledger_entries l
                LEFT JOIN transfers t ON t.id = l.transfer_id
                WHERE t.id IS NULL
                """);

  // 6. Global debit and credit totals.
  // Avoid duplicate reporting when transfer-level anomalies exist.
  Map<String, Object> sums = jdbc.queryForMap("""
                SELECT
                    COALESCE(SUM(amount)
                        FILTER (WHERE direction = 'debit'), 0) AS debit,
                    COALESCE(SUM(amount)
                        FILTER (WHERE direction = 'credit'), 0) AS credit
                FROM ledger_entries
                """);

  boolean hasTransferProblems = !jdbc.queryForList(badTransfers).isEmpty();

  if (!hasTransferProblems
          && !sums.get("debit").equals(sums.get("credit"))) {
   saveProblem(
           run, "books_balance", null,
           sums.get("debit"), sums.get("credit"), problems
   );
  }

  String status = problems.isEmpty()
          ? "passed"
          : "mismatches_found";

  jdbc.update("""
                UPDATE reconciliation_runs
                SET ended_at = now(),
                    status = ?,
                    checks_run = 6,
                    problem_count = ?
                WHERE id = ?
                """, status, problems.size(), run);

  return Map.of(
          "run_id", run,
          "status", status,
          "checks_run", 6,
          "problem_count", problems.size(),
          "problems", problems
  );
 }

 private void check(
         List<Map<String, Object>> out,
         long run,
         String name,
         String sql
 ) {
  for (var row : jdbc.queryForList(sql)) {
   saveProblem(
           run,
           name,
           ((Number) row.get("id")).longValue(),
           row.get("expected"),
           row.get("actual"),
           out
   );
  }
 }

 private void saveProblem(
         long run,
         String name,
         Long id,
         Object expected,
         Object actual,
         List<Map<String, Object>> out
 ) {
  jdbc.update("""
                INSERT INTO reconciliation_problems
                    (run_id, check_name, entity_id, expected, actual)
                VALUES (?, ?, ?, ?, ?)
                """,
          run, name, id,
          String.valueOf(expected),
          String.valueOf(actual)
  );

  out.add(Map.of(
          "check", name,
          "entity_id", id == null ? 0 : id,
          "expected", String.valueOf(expected),
          "actual", String.valueOf(actual)
  ));
 }
}
