package com.freddiemac.soa.model;

import java.io.Serializable;

public class LoanApplication implements Serializable {
    private static final long serialVersionUID = 1L;

    private String applicationId;
    private String applicantName;
    private String ssn;
    private double loanAmount;
    private String propertyAddress;
    private double propertyValue;
    private double monthlyIncome;
    private int creditScore;

    public LoanApplication() {}

    public LoanApplication(String applicationId, String applicantName, String ssn, double loanAmount, 
                           String propertyAddress, double propertyValue, double monthlyIncome) {
        this.applicationId = applicationId;
        this.applicantName = applicantName;
        this.ssn = ssn;
        this.loanAmount = loanAmount;
        this.propertyAddress = propertyAddress;
        this.propertyValue = propertyValue;
        this.monthlyIncome = monthlyIncome;
    }

    // Getters and Setters
    public String getApplicationId() { return applicationId; }
    public void setApplicationId(String applicationId) { this.applicationId = applicationId; }

    public String getApplicantName() { return applicantName; }
    public void setApplicantName(String applicantName) { this.applicantName = applicantName; }

    public String getSsn() { return ssn; }
    public void setSsn(String ssn) { this.ssn = ssn; }

    public double getLoanAmount() { return loanAmount; }
    public void setLoanAmount(double loanAmount) { this.loanAmount = loanAmount; }

    public String getPropertyAddress() { return propertyAddress; }
    public void setPropertyAddress(String propertyAddress) { this.propertyAddress = propertyAddress; }

    public double getPropertyValue() { return propertyValue; }
    public void setPropertyValue(double propertyValue) { this.propertyValue = propertyValue; }

    public double getMonthlyIncome() { return monthlyIncome; }
    public void setMonthlyIncome(double monthlyIncome) { this.monthlyIncome = monthlyIncome; }

    public int getCreditScore() { return creditScore; }
    public void setCreditScore(int creditScore) { this.creditScore = creditScore; }

    @Override
    public String toString() {
        return "LoanApplication{" +
                "id='" + applicationId + '\'' +
                ", applicant='" + applicantName + '\'' +
                ", ssn='" + ssn + '\'' +
                ", amount=$" + loanAmount +
                ", propValue=$" + propertyValue +
                '}';
    }
}
