package com.example.demo.event;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Slf4j
public class OvertimeSettledEventListener {

    /**
     * Fires ONLY after the settlement transaction has successfully committed to the DB.
     * If SMS fails here, the settlement data is already correct — log and retry separately.
     * If the DB rolled back, this method is never called.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOvertimeSettled(OvertimeSettledEvent event) {
        try {
            sendSms(event);
        } catch (Exception e) {
            // Log failure; do NOT crash — settlement data is already committed and correct.
            log.error("SMS notification failed for worker {} month {} amount {}. Manual retry needed. Error: {}",
                event.workerId(), event.month(), event.totalAmount(), e.getMessage());
        }
    }

    private void sendSms(OvertimeSettledEvent event) {
        // TODO: integrate with actual SMS provider (Twilio, MSG91, etc.)
        log.info("[SMS] Worker {} ({}): Your {} overtime of ₹{} has been settled.",
            event.workerName(), event.workerId(), event.month(), event.totalAmount());
    }
}
