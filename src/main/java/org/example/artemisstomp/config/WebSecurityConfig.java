package org.example.artemisstomp.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
public class WebSecurityConfig {
    @Bean
    SecurityFilterChain webSecurity(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/monitor.html", "/api/monitor").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/monitor.html", "/api/monitor").permitAll()
                        .anyRequest().authenticated())
                .formLogin(login -> login.defaultSuccessUrl("/", true))
                .logout(Customizer.withDefaults())
                .build();
    }

    @Bean
    UserDetailsService users(@Value("${chat.accounts.alice}") String alice,
                             @Value("${chat.accounts.bob}") String bob) {
        var encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        var user = User.builder().roles("CHAT").passwordEncoder(encoder::encode);
        return new InMemoryUserDetailsManager(
                user.username("alice").password(alice).build(),
                user.username("bob").password(bob).build());
    }
}
