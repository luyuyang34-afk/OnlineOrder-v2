package com.laioffer.onlineorder.integration;


import com.laioffer.onlineorder.service.CartService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


class CheckoutIntegrationTests extends IntegrationTestBase {


    @Autowired
    private CartService cartService;


    @Test
    void checkout_success_persistsOrder_decrementsStock_clearsCart() throws Exception {
        String email = newEmail();
        long customerId = signUp(email);
        long restaurant = createRestaurant();
        long burger = createMenuItem(restaurant, "Burger", "9.99", 5);
        long fries = createMenuItem(restaurant, "Fries", "3.50", 5);
        cartService.addMenuItemToCart(customerId, burger);
        cartService.addMenuItemToCart(customerId, burger);
        cartService.addMenuItemToCart(customerId, fries);

        mockMvc.perform(post("/cart/checkout").with(as(email)).header("Idempotency-Key", newKey()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total_price").value(23.48))
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.lines[0].menu_item_name").value("Burger"))
                .andExpect(jsonPath("$.lines[0].quantity").value(2));

        assertThat(stockOf(burger)).isEqualTo(3);
        assertThat(stockOf(fries)).isEqualTo(4);
        assertThat(cartLineCount(customerId)).isZero();
        assertThat(cartTotal(customerId)).isEqualByComparingTo("0");
        mockMvc.perform(get("/orders").with(as(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].total_price").value(23.48));
    }


    @Test
    void checkout_sameIdempotencyKeyTwice_returnsOriginalOrder_andChargesStockOnce() throws Exception {
        String email = newEmail();
        long customerId = signUp(email);
        long pizza = createMenuItem(createRestaurant(), "Pizza", "15.00", 10);
        cartService.addMenuItemToCart(customerId, pizza);
        String key = newKey();

        String first = mockMvc.perform(post("/cart/checkout").with(as(email)).header("Idempotency-Key", key))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        // The client retries (e.g. the first response was lost). Same key -> same order, nothing new is charged.
        String retry = mockMvc.perform(post("/cart/checkout").with(as(email)).header("Idempotency-Key", key))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(retry).isEqualTo(first);
        assertThat(orderCount(customerId)).isEqualTo(1);
        assertThat(stockOf(pizza)).isEqualTo(9);
    }


    @Test
    void checkout_newKeyAfterSuccess_isRejectedAsEmptyCart() throws Exception {
        String email = newEmail();
        long customerId = signUp(email);
        long pizza = createMenuItem(createRestaurant(), "Pizza", "15.00", 10);
        cartService.addMenuItemToCart(customerId, pizza);

        mockMvc.perform(post("/cart/checkout").with(as(email)).header("Idempotency-Key", newKey()))
                .andExpect(status().isCreated());
        // A double click that generated a different key finds the cart already empty: still only one order.
        mockMvc.perform(post("/cart/checkout").with(as(email)).header("Idempotency-Key", newKey()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Your cart is empty."));
        assertThat(orderCount(customerId)).isEqualTo(1);
    }


    @Test
    void checkout_emptyCart_returns409_andLeavesNoOrder() throws Exception {
        String email = newEmail();
        long customerId = signUp(email);

        mockMvc.perform(post("/cart/checkout").with(as(email)).header("Idempotency-Key", newKey()))
                .andExpect(status().isConflict());
        assertThat(orderCount(customerId)).isZero();
    }


    @Test
    void checkout_missingOrMalformedIdempotencyKey_returns400() throws Exception {
        String email = newEmail();
        signUp(email);

        mockMvc.perform(post("/cart/checkout").with(as(email))).andExpect(status().isBadRequest());
        mockMvc.perform(post("/cart/checkout").with(as(email)).header("Idempotency-Key", "bad key!"))
                .andExpect(status().isBadRequest());
    }


    @Test
    void checkout_oneLineOutOfStock_rollsBackEverything() throws Exception {
        String email = newEmail();
        long customerId = signUp(email);
        long restaurant = createRestaurant();
        long tea = createMenuItem(restaurant, "Tea", "2.00", 10);
        long cake = createMenuItem(restaurant, "Cake", "6.00", 1);
        cartService.addMenuItemToCart(customerId, tea);
        cartService.addMenuItemToCart(customerId, cake);
        // Someone else buys the last cake after it was added to this cart.
        jdbc.sql("UPDATE menu_items SET stock = 0 WHERE id = :id").param("id", cake).update();

        mockMvc.perform(post("/cart/checkout").with(as(email)).header("Idempotency-Key", newKey()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Cake is sold out."))
                .andExpect(jsonPath("$.menu_item_id").value(cake));

        // Tea was decremented first, then rolled back with the rest of the transaction.
        assertThat(stockOf(tea)).isEqualTo(10);
        assertThat(cartLineCount(customerId)).isEqualTo(2);
        assertThat(orderCount(customerId)).isZero();
    }


    @Test
    void checkout_evictsCachedMenu_soNewStockIsVisible() throws Exception {
        String email = newEmail();
        long customerId = signUp(email);
        long restaurant = createRestaurant();
        long taco = createMenuItem(restaurant, "Taco", "4.00", 5);

        mockMvc.perform(get("/restaurant/" + restaurant + "/menu"))
                .andExpect(jsonPath("$[0].stock").value(5));   // now cached
        cartService.addMenuItemToCart(customerId, taco);
        cartService.addMenuItemToCart(customerId, taco);
        mockMvc.perform(post("/cart/checkout").with(as(email)).header("Idempotency-Key", newKey()))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/restaurant/" + restaurant + "/menu"))
                .andExpect(jsonPath("$[0].stock").value(3));
    }


    @Test
    void adminPriceChange_evictsCachedMenu() throws Exception {
        long restaurant = createRestaurant();
        long salad = createMenuItem(restaurant, "Salad", "7.00", 5);

        mockMvc.perform(get("/restaurant/" + restaurant + "/menu")).andExpect(jsonPath("$[0].price").value(7.00));
        mockMvc.perform(get("/restaurants/menu")).andExpect(status().isOk());
        mockMvc.perform(patch("/admin/menu-items/" + salad).with(user(ADMIN_EMAIL).roles("USER", "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"price\": 8.50}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/restaurant/" + restaurant + "/menu")).andExpect(jsonPath("$[0].price").value(8.50));
        mockMvc.perform(get("/restaurants/menu"))
                .andExpect(jsonPath("$[?(@.id == " + restaurant + ")].menu_items[0].price").value(8.50));
    }


    @Test
    void responses_carryRequestId() throws Exception {
        mockMvc.perform(get("/restaurants/menu").header("X-Request-Id", "test-request-123"))
                .andExpect(header().string("X-Request-Id", "test-request-123"));
        mockMvc.perform(get("/restaurants/menu")).andExpect(header().exists("X-Request-Id"));
    }
}
