package com.freddiemac.soa.broker;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import com.freddiemac.soa.model.LoanApplication;
import com.freddiemac.soa.model.LoanResponse;

public class JmsBrokerMock {
    // Queues
    private final LinkedBlockingQueue<JmsMessage<LoanApplication>> requestQueue = new LinkedBlockingQueue<>();
    private final LinkedBlockingQueue<JmsMessage<LoanResponse>> responseQueue = new LinkedBlockingQueue<>();

    // Map to route callbacks based on Correlation ID
    private final Map<String, JmsResponseListener> responseListeners = new ConcurrentHashMap<>();

    private JmsRequestListener requestListener;
    private boolean running = false;
    private Thread brokerThread;

    public static class JmsMessage<T> {
        private final T payload;
        private final String correlationId;

        public JmsMessage(T payload, String correlationId) {
            this.payload = payload;
            this.correlationId = correlationId;
        }

        public T getPayload() { return payload; }
        public String getCorrelationId() { return correlationId; }
    }

    public interface JmsRequestListener {
        void onRequest(JmsMessage<LoanApplication> message);
    }

    public interface JmsResponseListener {
        void onResponse(JmsMessage<LoanResponse> message);
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        
        brokerThread = new Thread(() -> {
            System.out.println("\u001B[35m[JMS-BROKER] Broker started. Ready to route messages asynchronously.\u001B[0m");
            while (running) {
                try {
                    // 1. Dispatch Requests
                    while (!requestQueue.isEmpty() && requestListener != null) {
                        JmsMessage<LoanApplication> reqMsg = requestQueue.poll();
                        if (reqMsg != null) {
                            System.out.printf("\u001B[35m[JMS-BROKER] Routing Request (ID: %s) to Consumer...\u001B[0m%n", reqMsg.getCorrelationId());
                            // Dispatch to consumer in a separate worker thread to simulate async network hop
                            new Thread(() -> requestListener.onRequest(reqMsg)).start();
                        }
                    }

                    // 2. Dispatch Responses based on Correlation ID
                    while (!responseQueue.isEmpty()) {
                        JmsMessage<LoanResponse> resMsg = responseQueue.poll();
                        if (resMsg != null) {
                            String corrId = resMsg.getCorrelationId();
                            System.out.printf("\u001B[35m[JMS-BROKER] Routing Response (ID: %s) back to Callback Listener...\u001B[0m%n", corrId);
                            JmsResponseListener listener = responseListeners.remove(corrId);
                            if (listener != null) {
                                new Thread(() -> listener.onResponse(resMsg)).start();
                            } else {
                                System.out.printf("\u001B[31m[JMS-BROKER] [WARN] No active listener found for Correlation ID: %s (Dehydration / correlation mismatch?)\u001B[0m%n", corrId);
                            }
                        }
                    }

                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "JMS-Broker-Thread");
        brokerThread.start();
    }

    public synchronized void stop() {
        running = false;
        if (brokerThread != null) {
            brokerThread.interrupt();
        }
        System.out.println("\u001B[35m[JMS-BROKER] Broker stopped.\u001B[0m");
    }

    // Producer sends request
    public void sendRequest(LoanApplication payload, String correlationId) {
        System.out.printf("\u001B[34m[PRODUCER] Posting message to RequestQueue. CorrelationID: %s\u001B[0m%n", correlationId);
        requestQueue.add(new JmsMessage<>(payload, correlationId));
    }

    // Consumer sends response
    public void sendResponse(LoanResponse payload, String correlationId) {
        System.out.printf("\u001B[32m[CONSUMER] Posting response to ResponseQueue. CorrelationID: %s\u001B[0m%n", correlationId);
        responseQueue.add(new JmsMessage<>(payload, correlationId));
    }

    // Consumer registers to listen to requests
    public void registerRequestListener(JmsRequestListener listener) {
        this.requestListener = listener;
    }

    // Producer registers a response callback for a specific correlation ID
    public void registerResponseListener(String correlationId, JmsResponseListener listener) {
        this.responseListeners.put(correlationId, listener);
    }
}
