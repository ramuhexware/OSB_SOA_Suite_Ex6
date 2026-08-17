package com.freddiemac.soa.model;

import java.io.Serializable;

public class LoanResponse implements Serializable {
    private static final long serialVersionUID = 1L;

    private String applicationId;
    private String decision; // APPROVED, REJECTED, PENDING_MANUAL_REVIEW
    private String status;   // DISBURSED, REJECTED, PENDING
    private String notes;

    public LoanResponse() {}

    public LoanResponse(String applicationId, String decision, String status, String notes) {
        this.applicationId = applicationId;
        this.decision = decision;
        this.status = status;
        this.notes = notes;
    }

    // Getters and Setters
    public String getApplicationId() { return applicationId; }
    public void setApplicationId(String applicationId) { this.applicationId = applicationId; }

    public String getDecision() { return decision; }
    public void setDecision(String decision) { this.decision = decision; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    @Override
    public String toString() {
        return "LoanResponse{" +
                "id='" + applicationId + '\'' +
                ", decision='" + decision + '\'' +
                ", status='" + status + '\'' +
                ", notes='" + notes + '\'' +
                '}';
    }
}
