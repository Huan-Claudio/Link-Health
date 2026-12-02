package br.edu.pucgoias.linkhealth.config;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(LinkHealthSecurityProperties.class)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            LinkHealthSecurityProperties properties,
            ApiKeyAuthenticationFilter apiKeyAuthenticationFilter,
            MobileTokenAuthenticationFilter mobileTokenAuthenticationFilter,
            ApiRateLimitFilter apiRateLimitFilter,
            ApiKeyAuthenticationEntryPoint authenticationEntryPoint)
            throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .headers(
                        headers ->
                                headers.contentSecurityPolicy(
                                                policy ->
                                                        policy.policyDirectives(
                                                                "default-src 'self'; base-uri"
                                                                    + " 'self'; frame-ancestors"
                                                                    + " 'none'; form-action 'self';"
                                                                    + " img-src 'self' data:;"
                                                                    + " style-src 'self'"
                                                                    + " 'unsafe-inline'; script-src"
                                                                    + " 'self' 'unsafe-inline';"
                                                                    + " connect-src 'self'"))
                                        .frameOptions(frameOptions -> frameOptions.deny())
                                        .referrerPolicy(
                                                policy -> policy.policy(ReferrerPolicy.NO_REFERRER))
                                        .addHeaderWriter(
                                                new StaticHeadersWriter(
                                                        "Permissions-Policy",
                                                        "camera=(), microphone=(),"
                                                            + " geolocation=()")));

        if (!properties.isEnabled()) {
            http.authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll());
            return http.build();
        }

        properties.validate();
        if (properties.isRequireHttps()) {
            http.requiresChannel(channel -> channel.anyRequest().requiresSecure());
        }
        http.exceptionHandling(
                        exception -> exception.authenticationEntryPoint(authenticationEntryPoint))
                .authorizeHttpRequests(
                        authorize ->
                                authorize
                                        .requestMatchers(
                                                "/swagger-ui.html",
                                                "/swagger-ui/**",
                                                "/api-docs/**")
                                        .permitAll()
                                        .requestMatchers(HttpMethod.OPTIONS, "/**")
                                        .permitAll()
                                        .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/auth/register",
                                                "/api/v1/auth/mobile-session")
                                        .permitAll()
                                        .requestMatchers(
                                                "/api/v1/patients/*/shopping-items",
                                                "/api/v1/patients/*/shopping-items/**")
                                        .hasAnyAuthority("ROLE_API_CLIENT", "ROLE_MOBILE")
                                        .requestMatchers(
                                                "/api/v1/patients/*/recommended-products",
                                                "/api/v1/patients/*/recommended-products/**",
                                                "/api/v1/nutritionists/me/recommended-product-patients")
                                        .hasAnyAuthority("ROLE_API_CLIENT", "ROLE_MOBILE")
                                        .requestMatchers(
                                                "/api/v1/patients/*/water-intakes",
                                                "/api/v1/patients/*/water-intakes/**",
                                                "/api/v1/patients/*/meal-records",
                                                "/api/v1/patients/*/meal-records/**",
                                                "/api/v1/patients/*/meal-completions",
                                                "/api/v1/patients/*/daily-notes",
                                                "/api/v1/patients/*/weight-records",
                                                "/api/v1/patients/*/weight-records/**",
                                                "/api/v1/patients/*/evolution-photos",
                                                "/api/v1/patients/*/evolution-photos/**",
                                                "/api/v1/patients/*/records-summary",
                                                "/api/v1/patients/*/records-history",
                                                "/api/v1/patients/*/planned-meals",
                                                "/api/v1/patients/*/care-settings",
                                                "/api/v1/patients/*/evolution-assessments",
                                                "/api/v1/patients/*/evolution-assessments/**")
                                        .hasAnyAuthority("ROLE_API_CLIENT", "ROLE_MOBILE")
                                        .requestMatchers("/api/v1/patients/search", "/api/v1/me/follow-ups", "/api/v1/me", "/api/v1/me/**", "/api/v1/auth/logout",
                                                "/api/v1/follow-ups", "/api/v1/follow-ups/**",
                                                "/api/v1/nutritionists/*/follow-ups", "/api/v1/patients/*/follow-ups",
                                                "/api/v1/meal-plans/**")
                                        .hasAnyAuthority("ROLE_API_CLIENT", "ROLE_MOBILE")
                                        .anyRequest()
                                        .hasAuthority("ROLE_API_CLIENT"))
                .addFilterBefore(
                        apiKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(mobileTokenAuthenticationFilter, ApiKeyAuthenticationFilter.class)
                .addFilterBefore(apiRateLimitFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    ApiKeyAuthenticationFilter apiKeyAuthenticationFilter(LinkHealthSecurityProperties properties) {
        return new ApiKeyAuthenticationFilter(properties);
    }

    @Bean
    MobileTokenAuthenticationFilter mobileTokenAuthenticationFilter(MobileSessionService sessions) {
        return new MobileTokenAuthenticationFilter(sessions);
    }

    @Bean
    ApiKeyAuthenticationEntryPoint authenticationEntryPoint(ObjectMapper objectMapper) {
        return new ApiKeyAuthenticationEntryPoint(objectMapper);
    }

    @Bean
    ApiRateLimitFilter apiRateLimitFilter(
            LinkHealthSecurityProperties properties, ObjectMapper objectMapper) {
        return new ApiRateLimitFilter(properties.getRateLimitPerMinute(), objectMapper);
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(LinkHealthSecurityProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(properties.getAllowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        configuration.setAllowedHeaders(List.of("Content-Type", "X-API-Key", "Authorization"));
        configuration.setExposedHeaders(List.of("Content-Disposition"));
        configuration.setAllowCredentials(false);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }
}
