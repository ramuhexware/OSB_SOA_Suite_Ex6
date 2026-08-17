package com.freddiemac.soa.runner;

import com.freddiemac.soa.broker.JmsBrokerMock;
import com.freddiemac.soa.consumer.ConsumerService;
import com.freddiemac.soa.mediator.BpelOrchestratorMock;
import com.freddiemac.soa.model.LoanApplication;
import com.freddiemac.soa.model.LoanResponse;
import com.freddiemac.soa.producer.ProducerService;

public class SoaSimulationRunner {
    private static final int HTTP_PORT = 8091;

    public static void main(String[] args) {
        System.out.println("\u001B[1m\u001B[36m=============================================================");
        System.out.println("   ENTERPRISE INTEGRATION & SOA SUITE SIMULATION: EXERCISE 6");
        System.out.println("=============================================================\u001B[0m");

        try {
            // Scenario 1: Sync HTTP Communication
            runSyncHttpScenario();
            Thread.sleep(1500);

            // Scenario 2: Async JMS Communication
            runAsyncJmsScenario();
            Thread.sleep(1500);

            // Scenario 3: BPEL Orchestration & Saga Compensation
            runBpelOrchestrationScenario();

        } catch (Exception e) {
            System.err.println("Simulation failed with error: " + e.getMessage());
            e.printStackTrace();
        }

        System.out.println("\n\u001B[1m\u001B[36m=============================================================");
        System.out.println("   SIMULATION RUN COMPLETE!");
        System.out.println("=============================================================\u001B[0m");
    }

    private static void runSyncHttpScenario() throws Exception {
        printHeader("SCENARIO 1: SYNCHRONOUS POINT-TO-POINT HTTP (REST)");

        JmsBrokerMock broker = new JmsBrokerMock(); // not used in sync
        ConsumerService consumer = new ConsumerService(HTTP_PORT, null);
        ProducerService producer = new ProducerService();

        consumer.start();

        // Standard Loan (Expect Approved)
        LoanApplication app1 = new LoanApplication(
                "L-SYNC-101", "Alice Smith", "123-45-6789",
                250000.0, "123 Maple Dr", 300000.0, 8500.0
        );
        app1.setCreditScore(720);

        LoanResponse res1 = producer.sendSyncRequest(app1, HTTP_PORT);
        System.out.println("\u001B[34m[PRODUCER-HTTP] Received response: " + res1 + "\u001B[0m");

        // High DTI Loan (Expect Rejected)
        LoanApplication app2 = new LoanApplication(
                "L-SYNC-102", "Bob Johnson", "987-65-4321",
                500000.0, "456 Oak Ln", 520000.0, 3000.0
        );
        app2.setCreditScore(650);

        LoanResponse res2 = producer.sendSyncRequest(app2, HTTP_PORT);
        System.out.println("\u001B[34m[PRODUCER-HTTP] Received response: " + res2 + "\u001B[0m");

        consumer.stop();
    }

    private static void runAsyncJmsScenario() throws Exception {
        printHeader("SCENARIO 2: ASYNCHRONOUS DECOUPLED MESSAGE QUEUE (JMS)");

        JmsBrokerMock broker = new JmsBrokerMock();
        ConsumerService consumer = new ConsumerService(HTTP_PORT, broker);
        ProducerService producer = new ProducerService();

        broker.start();
        consumer.start();

        // Async Loan (Expect Approved via Callback)
        LoanApplication app1 = new LoanApplication(
                "L-ASYNC-201", "Charlie Brown", "234-56-7890",
                180000.0, "789 Pine St", 200000.0, 6000.0
        );
        app1.setCreditScore(710);

        final Object lock = new Object();

        producer.sendAsyncRequest(app1, broker, new JmsBrokerMock.JmsResponseListener() {
            @Override
            public void onResponse(JmsBrokerMock.JmsMessage<LoanResponse> message) {
                System.out.println("\u001B[34m[PRODUCER-CALLBACK] Callback Executed! Result payload: " + message.getPayload() + "\u001B[0m");
                synchronized (lock) {
                    lock.notify();
                }
            }
        });

        System.out.println("\u001B[34m[PRODUCER] ---> Processing other tasks while waiting asynchronously for Callback... <---\u001B[0m");
        
        synchronized (lock) {
            // Wait for callback notification (simulate asynchronous boundary waiting)
            lock.wait(5000);
        }

        consumer.stop();
        broker.stop();
    }

    private static void runBpelOrchestrationScenario() throws Exception {
        printHeader("SCENARIO 3: BPEL ORCHESTRATION, DEHYDRATION & SAGA COMPENSATION");

        BpelOrchestratorMock bpel = new BpelOrchestratorMock();

        // Case A: Standard Approved Orchestration
        LoanApplication appApproved = new LoanApplication(
                "L-BPEL-301", "Diana Prince", "345-67-8901",
                300000.0, "999 Amazon Rd", 350000.0, 9500.0
        );
        LoanResponse resA = bpel.executeOrchestration(appApproved);
        System.out.println("\u001B[36m[BPEL-CLIENT] Final response received: " + resA + "\u001B[0m");
        Thread.sleep(1000);

        // Case B: Watchlist Hit causing immediate BPEL Exit / Termination
        LoanApplication appSanctioned = new LoanApplication(
                "L-BPEL-302", "Voldemort", "000-00-6666",
                100000.0, "London Alley", 120000.0, 2000.0
        );
        LoanResponse resB = bpel.executeOrchestration(appSanctioned);
        System.out.println("\u001B[36m[BPEL-CLIENT] Final response received: " + resB + "\u001B[0m");
        Thread.sleep(1000);

        // Case C: Fraud Watchlist causing Fault and Saga Valuation Compensation (Refund)
        LoanApplication appCompensate = new LoanApplication(
                "L-BPEL-303", "Bruce Wayne", "111-22-9999", // SSN ends in 9999
                900000.0, "1007 Mountain Drive", 1000000.0, 50000.0
        );
        LoanResponse resC = bpel.executeOrchestration(appCompensate);
        System.out.println("\u001B[36m[BPEL-CLIENT] Final response received: " + resC + "\u001B[0m");
    }

    private static void printHeader(String title) {
        System.out.println("\n\u001B[1m\u001B[33m------------------------------------------------------------------");
        System.out.println("   " + title);
        System.out.println("------------------------------------------------------------------\u001B[0m");
    }
}
