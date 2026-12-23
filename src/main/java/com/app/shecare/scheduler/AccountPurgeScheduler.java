package com.app.shecare.scheduler;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.app.shecare.service.AccountService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class AccountPurgeScheduler {

    private final AccountService accountService;

    @Scheduled(cron = "0 30 2 * * *", zone = "Asia/Kolkata")
    public void purgeDeletedAccounts() {
        int count = accountService.purgeExpiredDeletedAccounts();
        log.info("Daily account purge complete — permanently deleted {} account(s)", count);
    }
}