// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.repository.Customer;
import com.cosmos.multiagent.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final CustomerService customerService;

    public ProfileController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping
    public ProfileResponse getProfile(CurrentUser currentUser) {
        Customer customer = customerService.ensureCustomer(currentUser);
        return ProfileResponse.from(customer);
    }

    @PutMapping
    public ProfileResponse updateProfile(
            CurrentUser currentUser,
            @Valid @RequestBody ProfileUpdateRequest request) {
        Customer updated = customerService.updateProfile(
                currentUser,
                request.phone(),
                request.preferredChannel());
        return ProfileResponse.from(updated);
    }

    public record ProfileUpdateRequest(
            @Pattern(regexp = "^(\\+[1-9]\\d{1,14})?$", message = "Phone must be in E.164 format, e.g. +14155552671")
            String phone,
            String preferredChannel) {
    }

    public record ProfileResponse(
            String userId,
            String tenantId,
            String email,
            String phone,
            String preferredChannel) {
        static ProfileResponse from(Customer c) {
            return new ProfileResponse(
                    c.getUserId(),
                    c.getTenantId(),
                    c.getEmail(),
                    c.getPhone(),
                    c.getPreferredChannel());
        }
    }
}
