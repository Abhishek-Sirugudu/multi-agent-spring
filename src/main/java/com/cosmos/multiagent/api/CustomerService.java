// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT License.
package com.cosmos.multiagent.api;

import com.cosmos.multiagent.repository.Customer;
import com.cosmos.multiagent.repository.CustomerRepository;
import com.cosmos.multiagent.security.CurrentUser;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Set;

@Service
public class CustomerService {

    private static final Set<String> ALLOWED_CHANNELS = Set.of("email", "phone", "none");

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    public Customer ensureCustomer(CurrentUser currentUser) {
        return customerRepository.findByUserId(currentUser.userId())
                .map(existing -> {
                    boolean changed = false;
                    if (currentUser.email() != null && !currentUser.email().equals(existing.getEmail())) {
                        existing.setEmail(currentUser.email());
                        changed = true;
                    }
                    if (currentUser.tenantId() != null && !currentUser.tenantId().equals(existing.getTenantId())) {
                        existing.setTenantId(currentUser.tenantId());
                        changed = true;
                    }
                    if (changed) {
                        existing.setUpdatedAt(Instant.now().toString());
                        return customerRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    String now = Instant.now().toString();
                    Customer customer = new Customer();
                    customer.setUserId(currentUser.userId());
                    customer.setTenantId(currentUser.tenantId());
                    customer.setEmail(currentUser.email());
                    customer.setPreferredChannel(currentUser.email() != null ? "email" : "none");
                    customer.setCreatedAt(now);
                    customer.setUpdatedAt(now);
                    return customerRepository.save(customer);
                });
    }

    public Customer updateProfile(CurrentUser currentUser, String phone, String preferredChannel) {
        Customer customer = ensureCustomer(currentUser);
        if (phone != null) {
            String trimmed = phone.trim();
            customer.setPhone(trimmed.isEmpty() ? null : trimmed);
        }
        if (preferredChannel != null && !preferredChannel.isBlank()) {
            String normalized = preferredChannel.trim().toLowerCase();
            if (!ALLOWED_CHANNELS.contains(normalized)) {
                throw new IllegalArgumentException("preferredChannel must be one of: email, phone, none");
            }
            customer.setPreferredChannel(normalized);
        }
        customer.setUpdatedAt(Instant.now().toString());
        return customerRepository.save(customer);
    }
}
