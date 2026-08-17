package com.freddiemac.soa.consumer;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import com.freddiemac.soa.broker.JmsBrokerMock;
import com.freddiemac.soa.model.LoanApplication;
import com.freddiemac.soa.model.LoanResponse;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class ConsumerService {
    private HttpServer httpServer;
    private final JmsBrokerMock jmsBroker;
    private final int port;

    public ConsumerService(int port, JmsBrokerMock jmsBroker) {
        this.port = port;
        this.jmsBroker = jmsBroker;
    }

    public void start() throws IOException {
        // 1. Start HTTP Server for Sync REST Communication
        httpServer = HttpServer.create(new InetSocketAddress(port), 0);
        httpServer.createContext("/loan/process", new LoanHttpHandler());
        httpServer.setExecutor(null); // default executor
        httpServer.start();
        System.out.printf("\u001B[32m[CONSUMER-HTTP] Sync HTTP Service started on port %d...\u001B[0m%n", port);

        // 2. Register JMS Request Listener for Async Communication
        if (jmsBroker != null) {
            jmsBroker.registerRequestListener(new JmsBrokerMock.JmsRequestListener() {
                @Override
                public void onRequest(JmsBrokerMock.JmsMessage<LoanApplication> message) {
                    LoanApplication app = message.getPayload();
                    String corrId = message.getCorrelationId();
                    
                    System.out.printf("\u001B[32m[CONSUMER-JMS] Asynchronously received Request: %s\u001B[0m%n", app);
                    
                    // Process loan application
                    LoanResponse response = evaluateLoan(app);
                    
                    // Simulate processing delay of 1.5 seconds
                    try { Thread.sleep(1500); } catch (InterruptedException ignored) {}

                    // Send response back via Broker
                    jmsBroker.sendResponse(response, corrId);
                }
            });
            System.out.println("\u001B[32m[CONSUMER-JMS] Async JMS Request Listener registered with Broker.\u001B[0m");
        }
    }

    public void stop() {
        if (httpServer != null) {
            httpServer.stop(0);
        }
        System.out.println("\u001B[32m[CONSUMER] Stopped HTTP and JMS consumers.\u001B[0m");
    }

    // Business Rules Decision Engine
    public static LoanResponse evaluateLoan(LoanApplication app) {
        String id = app.getApplicationId();
        double monthlyPayment = app.getLoanAmount() * 0.006;
        double dti = monthlyPayment / app.getMonthlyIncome();
        
        System.out.printf("\u001B[32m[CONSUMER-ENGINE] Evaluating Loan ID: %s | Applicant: %s | DTI: %.2f%% | Credit: %d\u001B[0m%n",
                id, app.getApplicantName(), dti * 100, app.getCreditScore());

        if (app.getSsn() != null && app.getSsn().replace("-", "").startsWith("999")) {
            return new LoanResponse(id, "REJECTED", "REJECTED", "Rejected: Watchlist Security Match (SSN start 999).");
        }
        if (app.getCreditScore() < 500) {
            return new LoanResponse(id, "REJECTED", "REJECTED", "Rejected: Credit score below minimum threshold (< 500).");
        }
        if (dti > 0.45) {
            return new LoanResponse(id, "REJECTED", "REJECTED", "Rejected: Debt-to-Income ratio exceeds limit (> 45%).");
        }
        if (app.getCreditScore() >= 700) {
            return new LoanResponse(id, "APPROVED", "DISBURSED", "Approved: Automated Underwriting Success.");
        }
        
        return new LoanResponse(id, "PENDING_MANUAL_REVIEW", "PENDING", "Pending: Boarderline credit/income profile requiring human review.");
    }

    // HTTP Handler for Sync Requests
    private static class LoanHttpHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1); // Method Not Allowed
                return;
            }

            // Read request body
            InputStream is = exchange.getRequestBody();
            BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
            
            // Parse Key-Value pairs (application/x-www-form-urlencoded or plain query style)
            Map<String, String> params = parseQuery(sb.toString());

            String id = params.getOrDefault("id", "SYS-000");
            String name = params.getOrDefault("name", "Unknown");
            String ssn = params.getOrDefault("ssn", "000-00-0000");
            double amount = Double.parseDouble(params.getOrDefault("amount", "0.0"));
            double val = Double.parseDouble(params.getOrDefault("val", "0.0"));
            double income = Double.parseDouble(params.getOrDefault("income", "0.0"));
            int score = Integer.parseInt(params.getOrDefault("score", "600"));

            LoanApplication app = new LoanApplication(id, name, ssn, amount, "Virtual Address", val, income);
            app.setCreditScore(score);

            System.out.printf("\u001B[32m[CONSUMER-HTTP] Synchronously received request: %s\u001B[0m%n", app);
            
            // Evaluate loan application
            LoanResponse response = evaluateLoan(app);

            // Respond back
            String responseStr = String.format("id=%s&decision=%s&status=%s&notes=%s",
                    response.getApplicationId(),
                    response.getDecision(),
                    response.getStatus(),
                    response.getNotes()
            );

            byte[] responseBytes = responseStr.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/x-www-form-urlencoded");
            exchange.sendResponseHeaders(200, responseBytes.length);
            OutputStream os = exchange.getResponseBody();
            os.write(responseBytes);
            os.close();

            System.out.printf("\u001B[32m[CONSUMER-HTTP] Sent synchronous response for ID: %s\u001B[0m%n", id);
        }

        private Map<String, String> parseQuery(String query) {
            Map<String, String> map = new HashMap<>();
            if (query == null || query.isEmpty()) return map;
            String[] pairs = query.split("&");
            for (String pair : pairs) {
                int idx = pair.indexOf("=");
                try {
                    String key = URLDecoder.decode(pair.substring(0, idx), "UTF-8");
                    String value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8");
                    map.put(key, value);
                } catch (Exception ignored) {}
            }
            return map;
        }
    }
}
