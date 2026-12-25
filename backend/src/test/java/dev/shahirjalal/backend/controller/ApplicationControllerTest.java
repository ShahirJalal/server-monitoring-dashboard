package dev.shahirjalal.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.shahirjalal.backend.config.SecurityConfig;
import dev.shahirjalal.backend.dto.ApplicationRequest;
import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.enums.Status;
import dev.shahirjalal.backend.exception.NotFoundException;
import dev.shahirjalal.backend.dto.ResponseTimes;
import dev.shahirjalal.backend.dto.UptimeSummary;
import dev.shahirjalal.backend.entity.StatusEvent;
import dev.shahirjalal.backend.service.ApplicationService;
import dev.shahirjalal.backend.service.FaviconService;
import dev.shahirjalal.backend.service.HealthCheckService;
import dev.shahirjalal.backend.service.ResponseTimeService;
import dev.shahirjalal.backend.service.UptimeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {ApplicationController.class, ApplicationAdminController.class})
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

    @MockitoBean
    private ResponseTimeService responseTimeService;

    @MockitoBean
    private FaviconService faviconService;

    private static final ApplicationEntity PUBLIC_APP = ApplicationEntity.builder()
            .id(1L).name("portfolio").port(8085).status(Status.RUNNING).publicVisible(true).build();
    private static final ApplicationEntity PRIVATE_APP = ApplicationEntity.builder()
            .id(2L).name("jenkins").port(8087).status(Status.RUNNING).publicVisible(false).build();

    @Test
    void visitors_onlySeePublicApplications() throws Exception {

        when(applicationService.findAll()).thenReturn(List.of(PUBLIC_APP, PRIVATE_APP));

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("portfolio"));
    }

    @Test
    void visitors_dontSeePortsOrCheckSettings() throws Exception {

        ApplicationEntity app = ApplicationEntity.builder()
                .id(1L).name("portfolio").port(8085).status(Status.RUNNING).publicVisible(true)
                .healthPath("/api/health").healthyStatusCodes("401").lastResponseMs(12).build();
        when(applicationService.findAll()).thenReturn(List.of(app));
        when(applicationService.findById(1L)).thenReturn(app);

        mockMvc.perform(get("/api/applications"))
                .andExpect(jsonPath("$[0].name").value("portfolio"))
                .andExpect(jsonPath("$[0].lastResponseMs").value(12))
                .andExpect(jsonPath("$[0].port").doesNotExist())
                .andExpect(jsonPath("$[0].healthPath").doesNotExist())
                .andExpect(jsonPath("$[0].healthyStatusCodes").doesNotExist())
                .andExpect(jsonPath("$[0].publicVisible").doesNotExist());

        mockMvc.perform(get("/api/applications/1"))
                .andExpect(jsonPath("$.name").value("portfolio"))
                .andExpect(jsonPath("$.port").doesNotExist());
    }

    @Test
    @WithMockUser
    void admins_stillGetFullRows() throws Exception {

        when(applicationService.findAll()).thenReturn(List.of(PUBLIC_APP));

        mockMvc.perform(get("/api/applications"))
                .andExpect(jsonPath("$[0].port").value(8085))
                .andExpect(jsonPath("$[0].publicVisible").value(true));
    }

    @Test
    @WithMockUser
    void admins_seeEveryApplication() throws Exception {

        when(applicationService.findAll()).thenReturn(List.of(PUBLIC_APP, PRIVATE_APP));

        mockMvc.perform(get("/api/applications"))
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void visitors_get404ForPrivateApplication_andItsHistory() throws Exception {

        when(applicationService.findById(2L)).thenReturn(PRIVATE_APP);

        mockMvc.perform(get("/api/applications/2")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/applications/2/history")).andExpect(status().isNotFound());
    }

    @Test
    void visitors_onlySeeEventsOfPublicApplications() throws Exception {

        when(applicationService.findAll()).thenReturn(List.of(PUBLIC_APP, PRIVATE_APP));
        when(applicationService.getRecentEvents(any(), eq(50))).thenReturn(List.of(
                StatusEvent.builder().id(1L).applicationId(1L).applicationName("portfolio")
                        .oldStatus(Status.RUNNING).newStatus(Status.DEGRADED).occurredAt(Instant.now()).build(),
                StatusEvent.builder().id(2L).applicationId(2L).applicationName("jenkins")
                        .oldStatus(Status.RUNNING).newStatus(Status.STOPPED).occurredAt(Instant.now()).build()));

        mockMvc.perform(get("/api/applications/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].applicationName").value("portfolio"));
    }

    @Test
    void events_rejectsOutOfRangeWindow() throws Exception {

        mockMvc.perform(get("/api/applications/events").param("hours", "1000"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void responseTimes_visitorsOnlyGetPublicIds() throws Exception {

        when(applicationService.findAll()).thenReturn(List.of(PUBLIC_APP, PRIVATE_APP));
        when(responseTimeService.get(ResponseTimeService.Range.HOUR, Set.of(1L)))
                .thenReturn(new ResponseTimes("1h", 60, List.of(), List.of()));

        mockMvc.perform(get("/api/applications/response-times").param("range", "1h"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.range").value("1h"));
    }

    @Test
    void checkAll_withoutAuth_isRejected() throws Exception {

        mockMvc.perform(post("/api/applications/check-all").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void uptime_isPublic() throws Exception {

        when(applicationService.findAll()).thenReturn(List.of(PUBLIC_APP));
        when(uptimeService.summarize(List.of(PUBLIC_APP))).thenReturn(List.of(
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

        when(applicationService.findAll()).thenReturn(List.of(PUBLIC_APP));

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("portfolio"));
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

    @Test
    void favicon_isServedSandboxedAndPrivatelyCached() throws Exception {

        ApplicationEntity app = ApplicationEntity.builder()
                .id(1L).name("portfolio").port(8085).url("https://example.com").publicVisible(true).build();
        when(applicationService.findById(1L)).thenReturn(app);
        when(faviconService.get("https://example.com"))
                .thenReturn(Optional.of(new FaviconService.Favicon(new byte[]{1, 2}, "image/svg+xml")));

        mockMvc.perform(get("/api/applications/1/favicon"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/svg+xml"))
                .andExpect(content().bytes(new byte[]{1, 2}))
                .andExpect(header().string("Cache-Control", "max-age=86400, private"))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("sandbox")));
    }

    @Test
    void favicon_missingIsA404() throws Exception {

        when(applicationService.findById(1L)).thenReturn(PUBLIC_APP);
        when(faviconService.get(any())).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/applications/1/favicon"))
                .andExpect(status().isNotFound());
    }

    @Test
    void favicon_ofAPrivateAppIsHiddenFromVisitors() throws Exception {

        when(applicationService.findById(2L)).thenReturn(PRIVATE_APP);

        mockMvc.perform(get("/api/applications/2/favicon"))
                .andExpect(status().isNotFound());
        org.mockito.Mockito.verifyNoInteractions(faviconService);
    }
}
