// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.client;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Scanner;
import java.util.stream.Collectors;

public class MultiAgentCliTester {

    private static final Logger logger = LoggerFactory.getLogger(MultiAgentCliTester.class);

    private static final String BASE_URL = "http://localhost:8080/api/chat";
    private static final String TENANT_ID = "default";
    private static final String USER_ID = "cli-user";

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        ObjectMapper objectMapper = new ObjectMapper();
        String sessionId;

        try {
            String sessionUrl = String.format("%s/tenant/%s/user/%s/session", BASE_URL, TENANT_ID, USER_ID);
            HttpURLConnection sessionConn = (HttpURLConnection) new URL(sessionUrl).openConnection();
            sessionConn.setRequestMethod("POST");
            sessionConn.setDoOutput(true);
            sessionConn.connect();

            try (BufferedReader sessionReader = new BufferedReader(new InputStreamReader(sessionConn.getInputStream()))) {
                sessionId = sessionReader.readLine().replace("\"", "").trim();
            }

            logger.info("Session created with ID: {}", sessionId);
        } catch (Exception e) {
            logger.error("Failed to create session.", e);
            return;
        }

        System.out.println("Enter your message (type 'exit' to quit):");

        while (true) {
            try {
                System.out.print("user: ");
                String input = scanner.nextLine();
                if ("exit".equalsIgnoreCase(input)) {
                    break;
                }

                String encodedInput = URLEncoder.encode(input, StandardCharsets.UTF_8);
                String completionUrl = String.format(
                        "%s/tenant/%s/user/%s/session/%s/completion?input=%s",
                        BASE_URL, TENANT_ID, USER_ID, sessionId, encodedInput
                );

                HttpURLConnection completionConn = (HttpURLConnection) new URL(completionUrl).openConnection();
                completionConn.setRequestMethod("POST");
                completionConn.setDoOutput(true);
                completionConn.connect();

                String responseJson;
                try (BufferedReader responseReader = new BufferedReader(new InputStreamReader(completionConn.getInputStream()))) {
                    responseJson = responseReader.lines().collect(Collectors.joining());
                }

                Map<String, Object> reply = objectMapper.readValue(responseJson, new TypeReference<>() {});
                String agent = reply.get("agent") != null ? String.valueOf(reply.get("agent")) : "assistant";
                String text = reply.get("text") != null ? String.valueOf(reply.get("text")) : "";

                if (text.isBlank()) {
                    System.out.println("(no agent responses)");
                } else {
                    System.out.println(agent + " agent: " + text);
                }
            } catch (Exception e) {
                logger.error("Error communicating with the API", e);
                System.out.println("An error occurred while communicating with the API.");
            }
        }
    }
}
