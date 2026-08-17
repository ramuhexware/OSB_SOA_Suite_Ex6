package com.freddiemac.soa.mediator;

import com.freddiemac.soa.model.LoanApplication;
import com.freddiemac.soa.model.LoanResponse;

public class BpelOrchestratorMock {

    // Simulating sub-components (Partner Links)
    private static class PartnerCreditService {
        public int getCreditScore(String ssn) {
            System.out.println("  \u001B[36m[BPEL-INVOKE] Calling PartnerLink: CreditBureauLink (Sync SOAP)...\u001B[0m");
            if (ssn.replace("-", "").startsWith("888")) return 620;
            if (ssn.replace("-", "").startsWith("999")) return 450;
            return 720;
        }
    }

    private static class PartnerValuationService {
        private double appraisalFeeReserved = 0.0;

        public double appraise(String address, double claimedValue) {
            System.out.println("  \u001B[36m[BPEL-INVOKE] Calling PartnerLink: ValuationLink (Sync SOAP)...\u001B[0m");
            System.out.println("  \u001B[36m[VALUATION-SERVICE] Reserving $500 appraisal fee...\u001B[0m");
            appraisalFeeReserved = 500.0;
            return claimedValue * 0.95; // Mock appraised value
        }

        public void refund(String address) {
            System.out.println("  \u001B[31m[BPEL-COMPENSATION] Triggering compensation on ValuationScope (appraisal refund)...\u001B[0m");
            System.out.printf("  \u001B[31m[VALUATION-SERVICE] Refunding reserved $%.2f fee for address: %s%n\u001B[0m", appraisalFeeReserved, address);
            appraisalFeeReserved = 0.0;
        }
    }

    private static class PartnerDisbursementService {
        public void disburse(String loanId, double amount) {
            System.out.printf("  \u001B[36m[BPEL-INVOKE] Calling PartnerLink: DisbursementLink | Disbursed $%.2f for Loan ID %s (SOAP)\u001B[0m%n", amount, loanId);
        }
    }

    private static class PartnerNotificationService {
        public void notifyUser(String name, String status) {
            System.out.printf("  \u001B[36m[BPEL-INVOKE] Calling PartnerLink: NotificationLink | Sent %s email to: %s (UMS Adapter)\u001B[0m%n", status, name);
        }
    }

    private final PartnerCreditService creditService = new PartnerCreditService();
    private final PartnerValuationService valuationService = new PartnerValuationService();
    private final PartnerDisbursementService disbursementService = new PartnerDisbursementService();
    private final PartnerNotificationService notificationService = new PartnerNotificationService();

    public LoanResponse executeOrchestration(LoanApplication app) {
        String id = app.getApplicationId();
        System.out.println("\n\u001B[36m[BPEL-PROCESS] ==================================================");
        System.out.printf("   STARTING BPEL ORCHESTRATION FOR LOAN ID: %s%n", id);
        System.out.println("==================================================\u001B[0m");

        // 1. <receive>
        System.out.println("\u001B[36m[BPEL] <receive name=\"ReceiveLoanRequest\" partnerLink=\"LoanClient\" operation=\"initiateLoan\"/>\u001B[0m");
        dehydrate(id, "RECEIVED");

        // 2. Security Watchlist Exit Check
        System.out.println("\u001B[36m[BPEL] <if> evaluating Sanction Watchlist match...\u001B[0m");
        if ("Voldemort".equalsIgnoreCase(app.getApplicantName()) || "000-00-6666".equals(app.getSsn())) {
            System.out.println("  \u001B[31m[BPEL-EXIT] SECURITY WATCHLIST HIT: Blocking process immediately.\u001B[0m");
            System.out.println("\u001B[36m[BPEL] <reply name=\"ReplyWatchlistHit\" partnerLink=\"LoanClient\" operation=\"initiateLoan\" faultName=\"SanctionListFault\"/>\u001B[0m");
            dehydrate(id, "BLOCKED");
            return new LoanResponse(id, "REJECTED", "REJECTED", "Security Exit: Applicant on Office of Foreign Assets Control sanction list.");
        }

        boolean valuationExecuted = false;

        try {
            // 3. Invoke Credit Check
            int score = creditService.getCreditScore(app.getSsn());
            app.setCreditScore(score);
            System.out.printf("  \u001B[36m[BPEL-ASSIGN] Credit Score assigned to XML variable: %d\u001B[0m%n", score);
            dehydrate(id, "CREDIT_CHECK_DONE");

            // 4. Valuation Scope
            System.out.println("\u001B[36m[BPEL] <scope name=\"ValuationScope\">\u001B[0m");
            double appraisedValue = valuationService.appraise(app.getPropertyAddress(), app.getPropertyValue());
            valuationExecuted = true;
            System.out.printf("  \u001B[36m[BPEL-ASSIGN] Appraised Value ($%.2f) assigned to variable.\u001B[0m%n", appraisedValue);
            dehydrate(id, "VALUATION_DONE");

            // 5. Fraud Alert Check (Simulating Watchlist fault throwing and compensation)
            System.out.println("\u001B[36m[BPEL] Checking Watchlist Fraud Alert...\u001B[0m");
            String cleanSsn = app.getSsn().replace("-", "").trim();
            if (cleanSsn.endsWith("9999")) {
                System.out.println("  \u001B[31m[BPEL-THROW] Throwing FraudAlertFault due to suspicious SSN suffix.\u001B[0m");
                throw new RuntimeException("FraudAlertFault");
            }

            // 6. Underwriting Decision (Simulated Rules Engine)
            System.out.println("\u001B[36m[BPEL] Invoking Underwriting Rules Engine...\u001B[0m");
            double monthlyPayment = app.getLoanAmount() * 0.006;
            double dti = monthlyPayment / app.getMonthlyIncome();
            String decision = "REJECTED";
            if (score >= 700 && dti <= 0.40) decision = "AUTO_APPROVED";
            else if (score >= 500 && dti <= 0.45) decision = "PENDING_MANUAL_REVIEW";

            dehydrate(id, "UNDERWRITING_DONE: " + decision);

            // 7. Routing based on Decision
            if ("AUTO_APPROVED".equals(decision)) {
                disbursementService.disburse(id, app.getLoanAmount());
                notificationService.notifyUser(app.getApplicantName(), "APPROVED");
                dehydrate(id, "COMPLETED_APPROVED");
                return new LoanResponse(id, "APPROVED", "DISBURSED", "Approved: Automated Underwriting Success.");
            } else if ("PENDING_MANUAL_REVIEW".equals(decision)) {
                System.out.println("\u001B[36m[BPEL] <humanTask name=\"ManualUnderwriterReview\" taskDefinition=\"ReviewTask\"/>\u001B[0m");
                System.out.println("  \u001B[36m[BPEL-DEHYDRATE] Suspending orchestration flow. Waiting for human approval...\u001B[0m");
                dehydrate(id, "SUSPENDED_FOR_MANUAL_REVIEW");
                return new LoanResponse(id, "PENDING_MANUAL_REVIEW", "PENDING", "Pending: Boarderline credit/income profile requiring human review.");
            } else {
                notificationService.notifyUser(app.getApplicantName(), "REJECTED");
                dehydrate(id, "COMPLETED_REJECTED");
                return new LoanResponse(id, "REJECTED", "REJECTED", "Rejected: Underwriting criteria not met.");
            }

        } catch (RuntimeException e) {
            // Fault Handler catching FraudAlertFault
            if ("FraudAlertFault".equals(e.getMessage())) {
                System.out.println("\u001B[31m[BPEL-CATCH] Caught faultName=\"ns1:FraudAlertFault\" in Global Scope.\u001B[0m");
                
                // Trigger compensation inside ValuationScope
                if (valuationExecuted) {
                    System.out.println("\u001B[31m[BPEL] <compensate target=\"ValuationScope\"/>\u001B[0m");
                    valuationService.refund(app.getPropertyAddress());
                }

                notificationService.notifyUser(app.getApplicantName(), "REJECTED_FRAUD_ALERT");
                dehydrate(id, "COMPENSATED_REJECTED");
                return new LoanResponse(id, "REJECTED", "REJECTED", "Saga compensated: Fraud watchlist match triggered valuation fee refund.");
            } else {
                throw e; // rethrow other exceptions
            }
        }
    }

    // BPEL Dehydration Store Simulation
    private void dehydrate(String id, String state) {
        System.out.printf("  \u001B[33m[BPEL-DEHYDRATION-STORE] Persisting instance state. ID: %s | State: %s | Thread: %s%n\u001B[0m",
                id, state, Thread.currentThread().getName());
        try { Thread.sleep(300); } catch (InterruptedException ignored) {} // simulate database write
    }
}
