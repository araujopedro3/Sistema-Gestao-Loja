package br.com.lojaderoupas;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class LojaRoupasApplication {
    public static void main(String[] args) {
        SpringApplication.run(LojaRoupasApplication.class, args);
    }
}
