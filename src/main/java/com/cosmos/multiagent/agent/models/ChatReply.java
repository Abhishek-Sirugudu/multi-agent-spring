// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.agent.models;

import java.time.Instant;

public record ChatReply(
        String sessionId,
        String agent,
        String text,
        Instant timestamp
) {}
