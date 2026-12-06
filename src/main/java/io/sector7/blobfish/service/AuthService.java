package io.sector7.blobfish.service;

import io.sector7.blobfish.domain.EmailAlreadyRegisteredException;
import io.sector7.blobfish.domain.Role;
import io.sector7.blobfish.domain.Tenant;
import io.sector7.blobfish.domain.TenantId;
import io.sector7.blobfish.domain.User;
import io.sector7.blobfish.domain.UserId;
import io.sector7.blobfish.repository.TenantRepository;
import io.sector7.blobfish.repository.UserRepository;
import io.sector7.blobfish.security.JwtService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, TenantRepository tenantRepository,
                        PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public String login(String email, String rawPassword) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("Credenciais invalidas"));

        if (!passwordEncoder.matches(rawPassword, user.passwordHash())) {
            throw new BadCredentialsException("Credenciais invalidas");
        }

        return jwtService.issue(user.id(), user.tenantId(), user.role());
    }

    /**
     * Cadastro self-service (IMPLEMENTATION_CHECKLIST.md, pre-requisito
     * do frontend) - cria um Tenant novo e o primeiro User dele
     * (OPERATOR), ja devolvendo um JWT pra nao precisar de um segundo
     * login logo depois de cadastrar.
     */
    public String register(String tenantName, String email, String rawPassword) {
        if (userRepository.findByEmail(email).isPresent()) {
            throw new EmailAlreadyRegisteredException("Esse email ja esta cadastrado");
        }

        Tenant tenant = tenantRepository.save(new Tenant(TenantId.newId(), tenantName));
        User user = userRepository.save(new User(
                UserId.newId(), tenant.id(), email, passwordEncoder.encode(rawPassword), Role.OPERATOR));

        return jwtService.issue(user.id(), user.tenantId(), user.role());
    }
}
