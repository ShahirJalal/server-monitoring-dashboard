package dev.shahirjalal.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.shahirjalal.backend.config.SecurityConfig;
import dev.shahirjalal.backend.dto.ApplicationRequest;
import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.enums.Status;
import dev.shahirjalal.backend.exception.NotFoundException;
import dev.shahirjalal.backend.dto.UptimeSummary;
import dev.shahirjalal.backend.service.ApplicationService;
import dev.shahirjalal.backend.service.HealthCheckService;
import dev.shahirjalal.backend.service.UptimeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ApplicationController.class)
@Import(SecurityConfig.class)
class ApplicationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ApplicationService applicationService;

    @MockitoBean
    private UptimeService uptimeService;

    @MockitoBean
    private HealthCheckService healthCheckService;

    @Test
    void uptime_isPublic() throws Exception {

        when(uptimeService.summarizeAll()).thenReturn(List.of(
                new UptimeSummary(1L, 99.5, java.util.Collections.nCopies(48, Status.RUNNING))));

        mockMvc.perform(get("/api/applications/uptime"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].uptimePercent7d").value(99.5))
                .andExpect(jsonPath("$[0].last24h.length()").value(48));
    }

    @Test
    void checkNow_withoutAuth_isRejected() throws Exception {

        mockMvc.perform(post("/api/applications/1/check").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser
    void checkNow_withAuth_runsCheck() throws Exception {

        when(healthCheckService.checkNow(1L)).thenReturn(
                ApplicationEntity.builder().id(1L).name("api").port(8080).status(Status.DEGRADED).build());

        mockMvc.perform(post("/api/applications/1/check").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEGRADED"));
    }

    @Test
    @WithMockUser
    void create_withInvalidHealthyCodes_returns400() throws Exception {

        ApplicationRequest request = new ApplicationRequest();
        request.setName("api");
        request.setPort(8080);
        request.setHealthyStatusCodes("401,abc");

        mockMvc.perform(post("/api/applications")
                        .with(csrf())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser
    void create_withInvalidHealthPath_returns400() throws Exception {

        ApplicationRequest request = new ApplicationRequest();
        request.setName("api");
        request.setPort(8080);
        request.setHealthPath("no-leading-slash");

        mockMvc.perform(post("/api/applications")
                        .with(csrf())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getAll_isPublic_noAuthRequired() throws Exception {

        when(applicationService.findAll()).thenReturn(List.of(
                ApplicationEntity.builder().id(1L).name("api").port(8080).status(Status.RUNNING).build()));

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("api"));
    }

    @Test
    void create_withoutAuth_isRejected() throws Exception {

        ApplicationRequest request = new ApplicationRequest();
        request.setName("api");
        request.setPort(8080);

        mockMvc.perform(post("/api/applications")
                        .with(csrf())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_withoutCsrfToken_isRejected() throws Exception {

        ApplicationRequest request = new ApplicationRequest();
        request.setName("api");
        request.setPort(8080);

        mockMvc.perform(post("/api/applications")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_authenticatedWithValidBody_returnsCreated() throws Exception {

        ApplicationRequest request = new ApplicationRequest();
        request.setName("api");
        request.setPort(8080);

        when(applicationService.save(any())).thenReturn(
                ApplicationEntity.builder().id(1L).name("api").port(8080).status(Status.UNKNOWN).build());

        mockMvc.perform(post("/api/applications")
                        .with(csrf())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("api"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void create_blankName_returnsBadRequest() throws Exception {

        ApplicationRequest request = new ApplicationRequest();
        request.setName("");
        request.setPort(8080);

        mockMvc.perform(post("/api/applications")
                        .with(csrf())
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    void getOne_missing_returnsNotFound() throws Exception {

        when(applicationService.findById(eq(404L))).thenThrow(new NotFoundException("Application not found: 404"));

        mockMvc.perform(get("/api/applications/404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void delete_authenticated_returnsNoContent() throws Exception {

        mockMvc.perform(delete("/api/applications/1").with(csrf()))
                .andExpect(status().isNoContent());
    }
}
