# Java Producer-Consumer Architecture & SOA/BPEL/OSB Mapping

This directory (**Exercise 6**) implements a standalone Java simulation of **Producer-Consumer communication patterns** (Synchronous REST/HTTP and Asynchronous JMS queues) and maps them directly to **Oracle SOA Suite 12c (BPEL)** and **Oracle Service Bus (OSB)** integration models.

---

## 1. Directory Structure

```
OSB_SOA_Suite_Ex6/
├── run_simulation.ps1          # Compilation and simulation runner script
├── README.md                   # This detailed architectural guide
└── src/
    └── com/
        └── freddiemac/
            └── soa/
                ├── model/
                │   ├── LoanApplication.java      # Request payload model
                │   └── LoanResponse.java         # Response payload model
                ├── broker/
                │   └── JmsBrokerMock.java        # Async JMS Broker simulator
                ├── producer/
                │   └── ProducerService.java      # Client sending requests (Sync & Async)
                ├── consumer/
                │   └── ConsumerService.java      # HTTP Server and JMS Listener
                └── mediator/
                │   └── BpelOrchestratorMock.java # Stateful BPEL process simulator
                └── runner/
                    └── SoaSimulationRunner.java  # Main orchestrator running scenarios
```

---

## 2. Java Communication Paradigms vs. SOA/OSB Mapping

In modern enterprise architectures (like Freddie Mac's Single-Family Mortgage systems), applications exchange data using various integration styles. The table below maps standard Java implementations to Oracle SOA Suite and OSB equivalents:

| Enterprise Concept | Java Implementation | Oracle SOA Suite (BPEL) | Oracle Service Bus (OSB) |
| :--- | :--- | :--- | :--- |
| **Data Contract** | POJOs (`LoanApplication.java`) | XML Schema Definitions (`.xsd`) | XML / WSDL Schemas |
| **Service Interface** | HTTP Endpoints (`HttpHandler`) | WSDL Operations (`portType`) | Proxy / Business Services |
| **Sync Communication** | Synchronous REST (`HttpURLConnection` POST) | Request-Response `<invoke>` / `<reply>` | Synchronous Route / Callout |
| **Async Communication** | JMS Broker Queue + Listeners | JMS Adapter + Correlation Sets | JMS Queue / Transport Bridge |
| **Stateful Orchestration**| Orchestrator Class with sequence logic | BPEL 2.0 Process Diagram (`.bpel`) | *N/A (OSB is stateless)* |
| **Transformation** | String key-value / URL decoding | XPath / XSLT Mapper / XQuery | XQuery / XSLT Transformation |
| **Fault Handling** | `try-catch` blocks | `<catch>` / `<catchAll>` activities | Pipeline Error Handlers |
| **State Persistence** | Dehydration log simulation | Dehydration Store (SOA Infra DB) | *N/A (Stateless routing)* |
| **Transaction Rollback**| Compensatory methods (`refund()`) | `<compensationHandler>` / `<compensate>` | Manual compensation client calls |

---

## 3. Deep-Dive: Mappings in Detail

### A. Synchronous Point-to-Point Communication (REST / SOAP)
*   **Java Pattern**: The `ProducerService` opens an HTTP connection directly to the `ConsumerService` on port `8091`. The thread blocks until the consumer evaluates the application (evaluating Debt-to-Income ratios) and returns a payload.
*   **SOA/OSB Equivalence**:
    *   This is the standard **Request-Reply pattern**.
    *   In **OSB**, a Proxy Service exposes a REST/SOAP interface. It receives the request and synchronously forwards it to a Business Service (the actual provider) via a **Routing Node**, returning the response downstream on the same HTTP thread.
    *   In **BPEL**, the process uses an `<invoke>` activity referencing a synchronous WSDL port. The BPEL execution thread waits for the service to respond before resuming sequence execution.

```java
// Java: Sync REST Call using native HttpURLConnection
URL url = new URL("http://localhost:8091/loan/process");
HttpURLConnection conn = (HttpURLConnection) url.openConnection();
conn.setRequestMethod("POST");
...
// Block and read response
int status = conn.getResponseCode();
```
```xml
<!-- BPEL equivalent: Synchronous Partner Link Invoke -->
<invoke name="InvokeCreditService" 
        partnerLink="CreditServiceRef" 
        portType="ns1:CreditProcessPort" 
        operation="processCreditCheck" 
        inputVariable="gRequest" 
        outputVariable="gResponse"/>
```

---

### B. Asynchronous Decoupled Message Exchange (JMS with Correlation)
*   **Java Pattern**:
    1. The Producer registers a callback listener in the `JmsBrokerMock` associated with a unique `correlationId` (the `applicationId`).
    2. The Producer posts the request to the `RequestQueue` and is immediately released to process other work (non-blocking).
    3. The Consumer picks up the request asynchronously from the queue, processes it, and publishes the response back to `ResponseQueue` with the same `correlationId`.
    4. The JMS Broker routes the response to the corresponding callback listener.
*   **SOA/OSB Equivalence**:
    *   **JMS Transport Adapter**: Oracle SOA / OSB use JMS queues (`jms/RequestQueue` / `jms/ResponseQueue`) mapped to WebLogic Server JMS Modules to decoupling traffic.
    *   **BPEL `<correlationSet>`**: Since BPEL processes can run for days (dehydrated to the database), when an asynchronous callback arrives, the BPEL engine needs to know *which* running process instance to wake up. It uses a **Correlation Set** (mapped to properties like `applicationId` or `ssn`). The incoming JMS message's header/body is matched to the correlation set, routing the response to the correct `<receive>` or `<pick>` activity inside the active BPEL instance.

```java
// Java: Async JMS registration with Correlation ID
broker.registerResponseListener(corrId, new JmsResponseListener() {
    @Override
    public void onResponse(JmsMessage<LoanResponse> message) {
        System.out.println("[PRODUCER-CALLBACK] Callback received for ID: " + message.getCorrelationId());
    }
});
broker.sendRequest(app, corrId);
```
```xml
<!-- BPEL equivalent: Correlation Set definition and asynchronous callback mapping -->
<correlationSets>
    <correlationSet name="LoanCorrelationSet" properties="ns1:loanApplicationId"/>
</correlationSets>
...
<!-- 1. Send asynchronous request -->
<invoke name="InvokeAsyncUnderwriter" partnerLink="UWLink" operation="initiate" inputVariable="request">
    <correlations>
        <correlation set="LoanCorrelationSet" initiate="yes" pattern="request"/>
    </correlations>
</invoke>
...
<!-- 2. BPEL engine dehydrates here, waiting for callback on another thread -->
<receive name="ReceiveCallback" partnerLink="UWLink" operation="callback" variable="response">
    <correlations>
        <correlation set="LoanCorrelationSet" initiate="no"/>
    </correlations>
</receive>
```

---

### C. BPEL Stateful Orchestration, Faults & Saga Compensation
*   **Java Pattern**: The `BpelOrchestratorMock` directs a sequence of steps: checks sanction list, executes Credit Check, initiates Property Valuation, checks Fraud alerts, runs Underwriting rules, and executes Disbursement/Notification.
*   **SOA/OSB Equivalence**:
    *   **Stateless vs. Stateful**: OSB is stateless and handles lightweight routing/transformation. BPEL is stateful, handling business workflows and transactions.
    *   **Watchlist Exits**: Simulated via `Voldemort` checking. If true, the BPEL process triggers a reply and exits. This maps to the `<exit>` activity in BPEL, which immediately terminates the process instance.
    *   **Compensation (Saga Rollback)**: If a late failure occurs (such as a Fraud Watchlist hit after the Property Valuation fee has been reserved), the orchestrator triggers compensation. In Java, this calls the `valuationService.refund()` method. In BPEL, this is implemented using a `<compensationHandler>` block within a `<scope>`:
        *   If the scope succeeds, its state and compensation routine are stored.
        *   If a subsequent step fails, a `<catch>` block throws a fault and executes `<compensate target="ValuationScope"/>`, undoing the transaction asynchronously.
    *   **Dehydration Store**: BPEL persists instance details at transaction boundaries (checkpointing) to ensure that if WebLogic Server crashes, the workflow can resume. In Java, this is simulated using `dehydrate(...)` logging.

```java
// Java: Scope compensation (Saga rollback)
try {
    double appraised = valuationService.appraise(address, val);
    valuationExecuted = true;
    
    if (ssn.endsWith("9999")) {
        throw new RuntimeException("FraudAlertFault");
    }
} catch (RuntimeException e) {
    if ("FraudAlertFault".equals(e.getMessage())) {
        if (valuationExecuted) {
            valuationService.refund(address); // Rollback / Compensate
        }
    }
}
```
```xml
<!-- BPEL equivalent: Scope containing a compensation handler and a global catch triggering compensation -->
<scope name="ValuationScope">
    <compensationHandler>
        <!-- Undo step if called by global catch -->
        <invoke name="RefundValuation" partnerLink="ValuationLink" operation="refund" inputVariable="refundRequest"/>
    </compensationHandler>
    <sequence>
        <invoke name="AppraiseProperty" partnerLink="ValuationLink" operation="appraise" inputVariable="appraiseRequest"/>
    </sequence>
</scope>
...
<!-- Global catch block -->
<catch faultName="ns1:FraudAlertFault">
    <sequence>
        <!-- Compensate ValuationScope specifically -->
        <compensate target="ValuationScope"/>
        <reply name="ReplyFraud" partnerLink="ClientLink" operation="initiate" faultName="ns1:FraudFault"/>
    </sequence>
</catch>
```

---

## 4. Execution & Verification

To compile the Java packages and execute the simulation suite, run the following command in PowerShell:

```powershell
powershell -ExecutionPolicy Bypass -File .\run_simulation.ps1
```

### Expected Output Structure
The output will trace the compilation, start the mock HTTP and JMS services, and execute three scenarios:
1.  **Scenario 1 (Sync HTTP)**: Synchronously sends requests to `http://localhost:8091/loan/process` and prints blocking response payloads.
2.  **Scenario 2 (Async JMS)**: Asynchronously posts messages to a mock queue, releases the calling thread to execute other work, and receives asynchronous callbacks routed by `correlationId`.
3.  **Scenario 3 (BPEL Orchestration)**: Traces stateful orchestration including `<receive>`, database dehydration checkpoints, `<exit>` activities for watchlist hits, and global `<catch>` fault handlers executing compensation rollbacks (Saga refunds).
"# OSB_SOA_Suite_Ex6" 
