package dev.shahirjalal.backend;

import dev.shahirjalal.backend.config.EnumConstraintCleanup;
import dev.shahirjalal.backend.config.SecurityConfig;
import dev.shahirjalal.backend.controller.ApplicationAdminController;
import dev.shahirjalal.backend.controller.AuthController;
import dev.shahirjalal.backend.controller.SystemController;
import dev.shahirjalal.backend.entity.ApplicationEntity;
import dev.shahirjalal.backend.enums.Status;
import dev.shahirjalal.backend.repository.ApplicationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The public deployment: read-only status board, nothing else. H2 needs the schema
 * created and writable connections to seed it; the real one uses neither.
 */
@SpringBootTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.datasource.hikari.read-only=false"})
@ActiveProfiles("public")
class PublicProfileTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private ApplicationRepository applicationRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        applicationRepository.deleteAll();
        applicationRepository.save(ApplicationEntity.builder()
                .name("portfolio").port(8085).status(Status.RUNNING).publicVisible(true).build());
        applicationRepository.save(ApplicationEntity.builder()
                .name("jenkins").port(8087).status(Status.RUNNING).publicVisible(false).build());
    }

    @Test
    void visitorsCanReadPublicApplications() throws Exception {

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("portfolio"))
                .andExpect(jsonPath("$[0].port").doesNotExist());

        mockMvc.perform(get("/api/applications/uptime")).andExpect(status().isOk());
        mockMvc.perform(get("/api/applications/response-times").param("range", "24h")).andExpect(status().isOk());
    }

    @Test
    void writesDontExist() throws Exception {

        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"port\":1}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/applications/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"port\":1}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/applications/1")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/applications/check-all")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/applications/1/check")).andExpect(status().isNotFound());
    }

    @Test
    void loginAndSystemEndpointsDontExist() throws Exception {

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/system/metrics")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/system/containers")).andExpect(status().isNotFound());
        mockMvc.perform(get("/actuator/env")).andExpect(status().isNotFound());
    }

    @Test
    void healthCheckStillAnswers() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void adminCodeAndSchedulingAreLeftOut() {

        assertThat(applicationContext.getBeansOfType(ApplicationAdminController.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(AuthController.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(SystemController.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(SecurityConfig.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(EnumConstraintCleanup.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class)).isEmpty();
    }
}
