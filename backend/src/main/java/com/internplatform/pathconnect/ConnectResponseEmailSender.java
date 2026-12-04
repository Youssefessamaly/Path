package com.internplatform.pathconnect;

public interface ConnectResponseEmailSender {

    void sendResponseAvailable(String recipientEmail, String representativeDisplayName, String companyName);
}
