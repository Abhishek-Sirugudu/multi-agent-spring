// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.agent.models;

public class ChatMessage {
    private String role;
    private String text;
    private String timestamp;

    public ChatMessage() {
    }

    public ChatMessage(String role, String text) {
        this(role, text, null);
    }

    public ChatMessage(String role, String text, String timestamp) {
        this.role = role;
        this.text = text;
        this.timestamp = timestamp;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
    }
}
