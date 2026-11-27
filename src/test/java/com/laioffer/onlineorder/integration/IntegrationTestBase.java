package com.laioffer.onlineorder.integration;


import com.laioffer.onlineorder.TestcontainersConfiguration;
import com.laioffer.onlineorder.service.CustomerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;


/**
 * Boots the whole app against a PostgreSQL container (schema from database-init.sql).
 * All subclasses share one Spring context and one container. Each test creates its own customers,
 * restaurant and dishes, so tests never depend on each other's data.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = {
        "quickbite.admin-emails=" + IntegrationTestBase.ADMIN_EMAIL,
        "logging.level.http.access=WARN"
})
public abstract class IntegrationTestBase {


    protected static final String ADMIN_EMAIL = "admin@quickbite.test";
    protected static final String PASSWORD = "correct-horse-1";


    @Autowired
    protected MockMvc mockMvc;


    @Autowired
    protected JdbcClient jdbc;


    @Autowired
    protected CustomerService customerService;


    protected static String newEmail() {
        return "user-" + UUID.randomUUID() + "@quickbite.test";
    }


    protected static String newKey() {
        return UUID.randomUUID().toString();
    }


    /** Signs up through the real service (bcrypt + empty cart) and returns the customer id. */
    protected long signUp(String email) {
        customerService.signUp(email, PASSWORD, "Test", "User");
        return customerId(email);
    }


    protected long customerId(String email) {
        return jdbc.sql("SELECT id FROM customers WHERE email = :email").param("email", email)
                .query(Long.class).single();
    }


    /** Acts as an already-authenticated user (the principal is a Spring Security User, as with form login). */
    protected static RequestPostProcessor as(String email) {
        return user(email).roles("USER");
    }


    protected long createRestaurant() {
        return jdbc.sql("INSERT INTO restaurants (name, address) VALUES (:name, 'Test St') RETURNING id")
                .param("name", "Test Kitchen " + UUID.randomUUID())
                .query(Long.class).single();
    }


    protected long createMenuItem(long restaurantId, String name, String price, int stock) {
        return jdbc.sql("""
                        INSERT INTO menu_items (restaurant_id, name, description, price, image_url, stock)
                        VALUES (:restaurantId, :name, '', :price, '', :stock) RETURNING id
                        """)
                .param("restaurantId", restaurantId)
                .param("name", name)
                .param("price", new BigDecimal(price))
                .param("stock", stock)
                .query(Long.class).single();
    }


    protected int stockOf(long menuItemId) {
        return jdbc.sql("SELECT stock FROM menu_items WHERE id = :id").param("id", menuItemId)
                .query(Integer.class).single();
    }


    protected int orderCount(long customerId) {
        return jdbc.sql("SELECT count(*) FROM orders WHERE customer_id = :customerId")
                .param("customerId", customerId).query(Integer.class).single();
    }


    protected int cartLineCount(long customerId) {
        return jdbc.sql("""
                        SELECT count(*) FROM order_items oi JOIN carts c ON c.id = oi.cart_id
                        WHERE c.customer_id = :customerId
                        """)
                .param("customerId", customerId).query(Integer.class).single();
    }


    protected BigDecimal cartTotal(long customerId) {
        return jdbc.sql("SELECT total_price FROM carts WHERE customer_id = :customerId")
                .param("customerId", customerId).query(BigDecimal.class).single();
    }
}
