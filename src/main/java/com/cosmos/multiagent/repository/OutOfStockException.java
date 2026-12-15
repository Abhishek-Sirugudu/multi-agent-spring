// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.repository;

public class OutOfStockException extends RuntimeException {
    public OutOfStockException(String productId, int requestedQty) {
        super("Insufficient stock for product " + productId + " (requested " + requestedQty + ")");
    }
}
