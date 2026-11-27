package com.laioffer.onlineorder.integration;


import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


class AuthIntegrationTests extends IntegrationTestBase {


    private static String signupJson(String email, String password) {
        return """
                {"email": "%s", "password": "%s", "first_name": "Ada", "last_name": "Lovelace"}
                """.formatted(email, password);
    }


    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/login").param("username", email).param("password", password))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }


    @Test
    void signupLoginLogout_fullSessionLifecycle() throws Exception {
        String email = newEmail();
        mockMvc.perform(post("/signup").contentType(MediaType.APPLICATION_JSON).content(signupJson(email, PASSWORD)))
                .andExpect(status().isCreated());

        MockHttpSession session = login(email, PASSWORD);
        mockMvc.perform(get("/cart").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_price").value(0))
                .andExpect(jsonPath("$.order_items").isEmpty());

        mockMvc.perform(post("/logout").session(session)).andExpect(status().isOk());
        mockMvc.perform(get("/cart").session(session)).andExpect(status().isUnauthorized());
    }


    @Test
    void signup_storesBcryptHashNotPlainText() throws Exception {
        String email = newEmail();
        mockMvc.perform(post("/signup").contentType(MediaType.APPLICATION_JSON).content(signupJson(email, PASSWORD)))
                .andExpect(status().isCreated());

        String stored = jdbc.sql("SELECT password FROM customers WHERE email = :email")
                .param("email", email).query(String.class).single();
        assertThat(stored).startsWith("{bcrypt}$2").doesNotContain(PASSWORD);
    }


    @Test
    void signup_duplicateEmail_returns409() throws Exception {
        String email = newEmail();
        mockMvc.perform(post("/signup").contentType(MediaType.APPLICATION_JSON).content(signupJson(email, PASSWORD)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/signup").contentType(MediaType.APPLICATION_JSON)
                        .content(signupJson(email.toUpperCase(), PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An account with this email already exists."));
    }


    @Test
    void signup_invalidInput_returns400() throws Exception {
        mockMvc.perform(post("/signup").contentType(MediaType.APPLICATION_JSON).content(signupJson("not-an-email", PASSWORD)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/signup").contentType(MediaType.APPLICATION_JSON).content(signupJson(newEmail(), "short")))
                .andExpect(status().isBadRequest());
    }


    @Test
    void login_wrongPassword_returns401() throws Exception {
        String email = newEmail();
        signUp(email);
        mockMvc.perform(post("/login").param("username", email).param("password", "wrong-password"))
                .andExpect(status().isUnauthorized());
    }


    @Test
    void protectedEndpoints_withoutSession_return401() throws Exception {
        mockMvc.perform(get("/cart")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/orders")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/cart/checkout").header("Idempotency-Key", newKey()))
                .andExpect(status().isUnauthorized());
    }


    @Test
    void publicEndpoints_workWithoutSession() throws Exception {
        mockMvc.perform(get("/restaurants/menu")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }


    @Test
    void adminEndpoint_regularUserForbidden_adminAllowed() throws Exception {
        long menuItemId = createMenuItem(createRestaurant(), "Dumplings", "8.00", 10);
        String body = "{\"stock\": 20}";

        String email = newEmail();
        signUp(email);
        mockMvc.perform(patch("/admin/menu-items/" + menuItemId).session(login(email, PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        if (jdbc.sql("SELECT count(*) FROM customers WHERE email = :e").param("e", ADMIN_EMAIL)
                .query(Integer.class).single() == 0) {
            signUp(ADMIN_EMAIL);
        }
        mockMvc.perform(patch("/admin/menu-items/" + menuItemId).session(login(ADMIN_EMAIL, PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stock").value(20));
    }
}
