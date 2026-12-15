// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.security;

public record CurrentUser(
        String userId,
        String tenantId,
        String email
) {}
