package com.freddiemac.soa.producer;

import com.freddiemac.soa.broker.JmsBrokerMock;
import com.freddiemac.soa.model.LoanApplication;
import com.freddiemac.soa.model.LoanResponse;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class ProducerService {

    // 1. Synchronous HTTP Communication
    public LoanResponse sendSyncRequest(LoanApplication app, int port) {
        System.out.printf("\u001B[34m[PRODUCER-HTTP] Sending synchronous request for Loan ID: %s...\u001B[0m%n", app.getApplicationId());
        try {
            URL url = new URL("http://localhost:" + port + "/loan/process");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");

            // Format body parameters
            String postData = String.format("id=%s&name=%s&ssn=%s&amount=%.2f&val=%.2f&income=%.2f&score=%d",
                    URLEncoder.encode(app.getApplicationId(), "UTF-8"),
                    URLEncoder.encode(app.getApplicantName(), "UTF-8"),
                    URLEncoder.encode(app.getSsn(), "UTF-8"),
                    app.getLoanAmount(),
                    app.getPropertyValue(),
                    app.getMonthlyIncome(),
                    app.getCreditScore()
            );

            // Write POST data
            try (OutputStream os = conn.getOutputStream()) {
                byte[] input = postData.getBytes(StandardCharsets.UTF_8);
                os.write(input, 0, input.length);
            }

            int status = conn.getResponseCode();
            if (status == 200) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    StringBuilder response = new StringBuilder();
                    String responseLine;
                    while ((responseLine = br.readLine()) != null) {
                        response.append(responseLine.trim());
                    }

                    // Parse Response Form-urlencoded
                    Map<String, String> params = parseResponse(response.toString());
                    return new LoanResponse(
                            params.get("id"),
                            params.get("decision"),
                            params.get("status"),
                            params.get("notes")
                    );
                }
            } else {
                System.out.println("\u001B[31m[PRODUCER-HTTP] Connection Failed. Response Code: " + status + "\u001B[0m");
            }
        } catch (Exception e) {
            System.out.println("\u001B[31m[PRODUCER-HTTP] [ERROR] " + e.getMessage() + "\u001B[0m");
        }
        return new LoanResponse(app.getApplicationId(), "ERROR", "REJECTED", "Sync invocation failed.");
    }

    // 2. Asynchronous JMS Communication
    public void sendAsyncRequest(LoanApplication app, JmsBrokerMock broker, final JmsBrokerMock.JmsResponseListener callback) {
        String corrId = app.getApplicationId();
        System.out.printf("\u001B[34m[PRODUCER-JMS] Preparing async message for Loan ID: %s | SSN: %s\u001B[0m%n", corrId, app.getSsn());

        // A. Register callback listener bound to this specific Correlation ID
        // This is identical to the BPEL engine instantiating a process, saving its correlation token,
        // and waiting for an incoming callback.
        broker.registerResponseListener(corrId, new JmsBrokerMock.JmsResponseListener() {
            @Override
            public void onResponse(JmsBrokerMock.JmsMessage<LoanResponse> message) {
                System.out.printf("\u001B[34m[PRODUCER-JMS] Received Callback for Correlation ID: %s\u001B[0m%n", message.getCorrelationId());
                callback.onResponse(message);
            }
        });

        // B. Publish request payload to queue
        broker.sendRequest(app, corrId);
    }

    private Map<String, String> parseResponse(String raw) {
        Map<String, String> map = new HashMap<>();
        String[] pairs = raw.split("&");
        for (String pair : pairs) {
            int idx = pair.indexOf("=");
            if (idx > 0) {
                map.put(pair.substring(0, idx), pair.substring(idx + 1));
            }
        }
        return map;
    }
}
