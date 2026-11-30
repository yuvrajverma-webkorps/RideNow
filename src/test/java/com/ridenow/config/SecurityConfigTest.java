package com.ridenow.config;

import com.ridenow.common.response.WelcomeController;
import com.ridenow.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = WelcomeController.class)
@Import(SecurityConfig.class)
class SecurityConfigTest {
    @Autowired
    MockMvc mvc;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    JwtService jwtService;

    @Test
    void welcomeAndHealthArePublicButUnknownApiNeedsAuthentication()
            throws Exception {
        mvc.perform(get("/api/v1/welcome")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/not-listed")).andExpect(status().isUnauthorized());
    }

    @Test
    void passengerAndDriverEndpointsEnforceTheirRoles()
            throws Exception {
        mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(
                "passenger").roles("PASSENGER"))).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/drivers/rides/active").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(
                "passenger").roles("PASSENGER"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/drivers/rides/active").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(
                "driver").roles("DRIVER"))).andExpect(status().isNotFound());
    }

    @Test
    void adminApisRequireAdminAndPublicRegistrationAndFarePostAreOpen()
            throws Exception {
        mvc.perform(get("/api/v1/admin/users")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/users").with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(
                "passenger").roles("PASSENGER"))).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/passengers/register")).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/fares/estimate")).andExpect(status().isNotFound());
    }
}
