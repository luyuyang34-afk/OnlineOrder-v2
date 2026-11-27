package com.laioffer.onlineorder.service;


import com.laioffer.onlineorder.entity.CartEntity;
import com.laioffer.onlineorder.entity.CustomerEntity;
import com.laioffer.onlineorder.exception.ConflictException;
import com.laioffer.onlineorder.repository.CartRepository;
import com.laioffer.onlineorder.repository.CustomerRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.UserDetailsManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;


@Service
public class CustomerService {


    private final CartRepository cartRepository;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserDetailsManager userDetailsManager;
    private final Set<String> adminEmails;


    public CustomerService(
            CartRepository cartRepository,
            CustomerRepository customerRepository,
            PasswordEncoder passwordEncoder,
            UserDetailsManager userDetailsManager,
            @Value("${quickbite.admin-emails:}") List<String> adminEmails) {
        this.cartRepository = cartRepository;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.userDetailsManager = userDetailsManager;
        this.adminEmails = adminEmails.stream()
                .map(email -> email.trim().toLowerCase(Locale.ROOT))
                .filter(email -> !email.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
    }


    @Transactional
    public void signUp(String email, String password, String firstName, String lastName) {
        email = email.trim().toLowerCase(Locale.ROOT);
        // Accounts listed in ADMIN_EMAILS may change menu prices and stock (/admin/**).
        String[] roles = adminEmails.contains(email) ? new String[]{"USER", "ADMIN"} : new String[]{"USER"};
        UserDetails user = User.builder()
                .username(email)
                .password(passwordEncoder.encode(password))
                .roles(roles)
                .build();
        try {
            userDetailsManager.createUser(user);
        } catch (DuplicateKeyException e) {
            throw new ConflictException("An account with this email already exists.");
        }
        customerRepository.updateNameByEmail(email, firstName, lastName);


        CustomerEntity savedCustomer = customerRepository.findByEmail(email);
        CartEntity cart = new CartEntity(null, savedCustomer.id(), BigDecimal.ZERO);
        cartRepository.save(cart);
    }


    public CustomerEntity getCustomerByEmail(String email) {
        return customerRepository.findByEmail(email);
    }
}
