// com.library.model.Reader.java
package com.library.model;

import java.util.Date;

//读者实体类
public class Reader {
    private int rdId;
    private String rdName;
    private String rdType;
    private String state;
    private String phone;
    private String email;
    private int borrowCount;
    private int maxBorrowLimit;
    private Date registerDate;
    private Date expiryDate;
    private double penaltyAmount;

    // 构造函数
    public Reader() {}

    public Reader(int rdId, String rdName, String rdType, String state,
                  String phone, String email, int borrowCount, int maxBorrowLimit,
                  Date registerDate, Date expiryDate, double penaltyAmount) {
        this.rdId = rdId;
        this.rdName = rdName;
        this.rdType = rdType;
        this.state = state;
        this.phone = phone;
        this.email = email;
        this.borrowCount = borrowCount;
        this.maxBorrowLimit = maxBorrowLimit;
        this.registerDate = registerDate;
        this.expiryDate = expiryDate;
        this.penaltyAmount = penaltyAmount;
    }

    // Getter和Setter
    public int getRdId() { return rdId; }
    public void setRdId(int rdId) { this.rdId = rdId; }

    public String getRdName() { return rdName; }
    public void setRdName(String rdName) { this.rdName = rdName; }

    public String getRdType() { return rdType; }
    public void setRdType(String rdType) { this.rdType = rdType; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public int getBorrowCount() { return borrowCount; }
    public void setBorrowCount(int borrowCount) { this.borrowCount = borrowCount; }

    public int getMaxBorrowLimit() { return maxBorrowLimit; }
    public void setMaxBorrowLimit(int maxBorrowLimit) { this.maxBorrowLimit = maxBorrowLimit; }

    public Date getRegisterDate() { return registerDate; }
    public void setRegisterDate(Date registerDate) { this.registerDate = registerDate; }

    public Date getExpiryDate() { return expiryDate; }
    public void setExpiryDate(Date expiryDate) { this.expiryDate = expiryDate; }

    public double getPenaltyAmount() { return penaltyAmount; }
    public void setPenaltyAmount(double penaltyAmount) { this.penaltyAmount = penaltyAmount; }

    @Override
    public String toString() {
        return "Reader{" +
                "rdId=" + rdId +
                ", rdName='" + rdName + '\'' +
                ", rdType='" + rdType + '\'' +
                ", state='" + state + '\'' +
                ", phone='" + phone + '\'' +
                ", email='" + email + '\'' +
                ", borrowCount=" + borrowCount +
                ", maxBorrowLimit=" + maxBorrowLimit +
                ", registerDate=" + registerDate +
                ", expiryDate=" + expiryDate +
                ", penaltyAmount=" + penaltyAmount +
                '}';
    }
}