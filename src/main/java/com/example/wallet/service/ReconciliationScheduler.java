package com.example.wallet.service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component
public class ReconciliationScheduler {
 private final ReconciliationService service;
 public ReconciliationScheduler(ReconciliationService service){this.service=service;}
 @Scheduled(cron="${app.reconciliation-cron:0 0 2 * * *}",zone="UTC")
 public void nightly(){service.run();}
}
