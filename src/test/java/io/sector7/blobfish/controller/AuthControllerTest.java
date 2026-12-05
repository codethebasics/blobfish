package io.sector7.blobfish.controller;

import io.sector7.blobfish.domain.Role;
import io.sector7.blobfish.domain.Tenant;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.domain.User;
import io.sector7.blobfish.domain.UserId;
import io.sector7.blobfish.repository.TenantRepository;
import io.sector7.blobfish.repository.UserRepository;
import io.sector7.blobfish.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void seedUser() {
        Tenant tenant = new Tenant(TenantId.newId(), "Clinica Sorriso");
        tenantRepository.save(tenant);

        User user = new User(
                UserId.newId(),
                tenant.id(),
                "operador@clinicasorriso.com",
                passwordEncoder.encode("senha-correta"),
                Role.OPERATOR);
        userRepository.save(user);
    }

    @Test
    void loginComCredenciaisCorretasDevolveToken() throws Exception {
        mockMvc.perform(post("/v1/auth/login")
                        .contentType("application/json")
                        .content("""
                                {"email":"operador@clinicasorriso.com","password":"senha-correta"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void loginComSenhaErradaDevolve401() throws Exception {
        mockMvc.perform(post("/v1/auth/login")
                        .contentType("application/json")
                        .content("""
                                {"email":"operador@clinicasorriso.com","password":"senha-errada"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginComEmailDesconhecidoDevolve401() throws Exception {
        mockMvc.perform(post("/v1/auth/login")
                        .contentType("application/json")
                        .content("""
                                {"email":"nao-existe@clinicasorriso.com","password":"qualquer"}
                                """))
                .andExpect(status().isUnauthorized());
    }
}
