package com.laioffer.onlineorder.integration;


import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


class CartIntegrationTests extends IntegrationTestBase {


    private void add(String email, long menuItemId) throws Exception {
        mockMvc.perform(post("/cart").with(as(email)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menu_id\": " + menuItemId + "}"))
                .andExpect(status().isOk());
    }


    @Test
    void addItem_twice_increasesQuantityAndTotal() throws Exception {
        String email = newEmail();
        long customerId = signUp(email);
        long noodles = createMenuItem(createRestaurant(), "Noodles", "12.50", 10);

        add(email, noodles);
        add(email, noodles);

        mockMvc.perform(get("/cart").with(as(email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order_items.length()").value(1))
                .andExpect(jsonPath("$.order_items[0].quantity").value(2))
                .andExpect(jsonPath("$.total_price").value(25.00));
        assertThat(cartTotal(customerId)).isEqualByComparingTo("25.00");
    }


    @Test
    void addItem_unknownMenuItem_returns404() throws Exception {
        String email = newEmail();
        signUp(email);
        mockMvc.perform(post("/cart").with(as(email)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menu_id\": 99999999}"))
                .andExpect(status().isNotFound());
    }


    @Test
    void addItem_missingMenuId_returns400() throws Exception {
        String email = newEmail();
        signUp(email);
        mockMvc.perform(post("/cart").with(as(email)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }


    @Test
    void addItem_soldOut_returns409() throws Exception {
        String email = newEmail();
        long customerId = signUp(email);
        long soldOut = createMenuItem(createRestaurant(), "Seasonal Pie", "4.00", 0);

        mockMvc.perform(post("/cart").with(as(email)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menu_id\": " + soldOut + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Seasonal Pie is sold out."));
        assertThat(cartLineCount(customerId)).isZero();
    }


    @Test
    void addItem_moreThanStock_returns409() throws Exception {
        String email = newEmail();
        signUp(email);
        long lastOne = createMenuItem(createRestaurant(), "Last Bun", "3.00", 1);

        add(email, lastOne);
        mockMvc.perform(post("/cart").with(as(email)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menu_id\": " + lastOne + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Only 1 left of Last Bun."));
    }


    @Test
    void updateQuantity_thenRemove_recalculatesTotal() throws Exception {
        String email = newEmail();
        long customerId = signUp(email);
        long restaurant = createRestaurant();
        long rice = createMenuItem(restaurant, "Rice", "2.00", 10);
        long soup = createMenuItem(restaurant, "Soup", "5.25", 10);
        add(email, rice);
        add(email, soup);

        mockMvc.perform(put("/cart/items/" + rice).with(as(email)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\": 3}"))
                .andExpect(status().isOk());
        assertThat(cartTotal(customerId)).isEqualByComparingTo(new BigDecimal("11.25"));

        mockMvc.perform(put("/cart/items/" + soup).with(as(email)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\": 0}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/cart").with(as(email)))
                .andExpect(jsonPath("$.order_items.length()").value(1))
                .andExpect(jsonPath("$.total_price").value(6.00));
    }


    @Test
    void updateQuantity_invalidOrMissingItem_isRejected() throws Exception {
        String email = newEmail();
        signUp(email);
        long rice = createMenuItem(createRestaurant(), "Rice", "2.00", 10);

        mockMvc.perform(put("/cart/items/" + rice).with(as(email)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\": 1}"))
                .andExpect(status().isNotFound());

        add(email, rice);
        mockMvc.perform(put("/cart/items/" + rice).with(as(email)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\": -1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/cart/items/" + rice).with(as(email)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\": 11}"))
                .andExpect(status().isConflict());
    }
}
