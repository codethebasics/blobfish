package io.sector7.blobfish.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.http.HttpStatus;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * Sem allowCredentials - o painel manda o JWT no header
     * Authorization, nunca em cookie, entao nao precisa da combinacao
     * mais restritiva (origem exata + credentials) exigida pelo spec
     * de CORS quando cookies estao envolvidos.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(properties.allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, JwtService jwtService, CorsConfigurationSource corsConfigurationSource) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptionHandling -> exceptionHandling
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(authorize -> authorize
                        // Preflight de CORS nunca carrega Authorization - precisa
                        // passar antes do catch-all .anyRequest().authenticated(),
                        // senao o browser nunca chega a mandar a chamada real.
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // O forward interno do Spring Boot pra renderizar a resposta de
                        // erro (BasicErrorController) e uma requisicao nova, que passa de
                        // novo pelo filtro de seguranca - sem isso, QUALQUER erro (400 de
                        // validacao, 500 de excecao nao mapeada etc.) e mascarado como 401
                        // pelo anyRequest().authenticated() abaixo, antes do corpo/status
                        // real chegar no cliente.
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/v1/auth/login", "/v1/auth/register", "/actuator/health", "/actuator/info").permitAll()
                        // Maquina-a-maquina (Bailey -> Blobfish): autenticado por HMAC
                        // por agente dentro do controller, nao pelo JWT do painel.
                        .requestMatchers("/v1/agents/*/events").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(new JwtAuthenticationFilter(jwtService), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
