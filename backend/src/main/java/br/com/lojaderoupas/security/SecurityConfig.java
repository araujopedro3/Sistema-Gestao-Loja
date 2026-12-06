package br.com.lojaderoupas.security;

import br.com.lojaderoupas.shared.Erro;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.authentication.session.CompositeSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.RegisterSessionAuthenticationStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.session.HttpSessionEventPublisher;

@Configuration
@EnableWebSecurity
class SecurityConfig {

    private static final String CSP = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; "
        + "font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    private final ObjectMapper json;

    SecurityConfig(ObjectMapper json) { this.json = json; }

    @Bean
    SecurityFilterChain cadeia(HttpSecurity http, SecurityContextRepository contextos, SessionRegistry registro, CsrfTokenRepository csrf,
                               AuditoriaService auditoria) throws Exception {
        var csrfHandler = new CsrfTokenRequestAttributeHandler();
        csrfHandler.setCsrfRequestAttributeName(null); // resolve o token em toda requisição, garantindo o cookie para a SPA
        return http
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/auth/login", "/api/auth/csrf", "/api/saude", "/api/identidade").permitAll()
                .requestMatchers("/api/**").authenticated()
                .requestMatchers(HttpMethod.GET, "/**").permitAll() // arquivos estáticos do frontend
                .anyRequest().denyAll())
            .csrf(c -> c.csrfTokenRepository(csrf).csrfTokenRequestHandler(csrfHandler))
            .securityContext(c -> c.securityContextRepository(contextos))
            .requestCache(AbstractHttpConfigurer::disable)
            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .sessionManagement(s -> s.maximumSessions(-1).sessionRegistry(registro)
                .expiredSessionStrategy(e -> naoAutenticado(e.getResponse())))
            .logout(l -> l.logoutUrl("/api/auth/logout").deleteCookies("LOJA_SESSAO")
                .addLogoutHandler((req, res, auth) -> {
                    if (auth != null && auth.getPrincipal() instanceof UsuarioAutenticado u) auditoria.registrarComo(u.id(), "LOGOUT", "USUARIO", u.id(), null);
                })
                .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> naoAutenticado(res))
                .accessDeniedHandler((req, res, ex) -> escrever(res, new Erro(403, "SEM_PERMISSAO", "Sessão expirada ou operação não permitida. Recarregue a página."))))
            .headers(h -> h
                .contentSecurityPolicy(c -> c.policyDirectives(CSP))
                .frameOptions(HeadersConfigurer.FrameOptionsConfig::deny)
                .referrerPolicy(r -> r.policy(ReferrerPolicy.SAME_ORIGIN))
                .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=()")))
            .build();
    }

    private void naoAutenticado(HttpServletResponse res) throws IOException {
        escrever(res, new Erro(401, "NAO_AUTENTICADO", "Entre para continuar."));
    }

    private void escrever(HttpServletResponse res, Erro erro) throws IOException {
        res.setStatus(erro.status());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        json.writeValue(res.getWriter(), erro);
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        var r = CookieCsrfTokenRepository.withHttpOnlyFalse();
        r.setCookieCustomizer(c -> c.sameSite("Strict"));
        return r;
    }

    @Bean
    SessionAuthenticationStrategy sessionAuthenticationStrategy(SessionRegistry registro, CsrfTokenRepository csrf) {
        return new CompositeSessionAuthenticationStrategy(List.of(new ChangeSessionIdAuthenticationStrategy(),
            new RegisterSessionAuthenticationStrategy(registro), new CsrfAuthenticationStrategy(csrf)));
    }

    @Bean
    SecurityContextRepository securityContextRepository() { return new HttpSessionSecurityContextRepository(); }

    @Bean
    SessionRegistry sessionRegistry() { return new SessionRegistryImpl(); }

    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() { return new HttpSessionEventPublisher(); }

    /** BCrypt, com prefixo de algoritmo para permitir evolução. */
    @Bean
    PasswordEncoder passwordEncoder() { return PasswordEncoderFactories.createDelegatingPasswordEncoder(); }
}
