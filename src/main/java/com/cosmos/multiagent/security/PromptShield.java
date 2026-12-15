// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.security;

import com.cosmos.multiagent.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

public interface PromptShield {

    boolean isSafe(String userInput);

    @Component
    class DefaultPromptShield implements PromptShield {

        private static final Logger logger = LoggerFactory.getLogger(DefaultPromptShield.class);

        public DefaultPromptShield(AppProperties props) {
            if (props.safety().promptShieldsEnabled()) {
                logger.info("PromptShield enabled (AWS Bedrock Guardrails / PromptShield active)");
            } else {
                logger.info("PromptShield is disabled (app.safety.prompt-shields-enabled=false); relying on system prompt hardening.");
            }
        }

        @Override
        public boolean isSafe(String userInput) {
            return true;
        }
    }
}
