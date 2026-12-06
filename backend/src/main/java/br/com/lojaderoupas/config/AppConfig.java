package br.com.lojaderoupas.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import java.io.IOException;
import java.time.Clock;
import java.time.ZoneId;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class AppConfig {

    private static final Pattern BRANCO = Pattern.compile("[\\s\\p{Z}\\p{Cf}]*");

    @Bean
    Clock relogio(@Value("${app.zona}") String zona) {
        return Clock.system(ZoneId.of(zona));
    }

    /** Texto formado só por espaços (inclusive Unicode) equivale a vazio, para que @NotBlank o recuse. */
    @Bean
    SimpleModule textoEmBranco() {
        return new SimpleModule().addDeserializer(String.class, new StdScalarDeserializer<>(String.class) {
            @Override
            public String deserialize(JsonParser p, DeserializationContext c) throws IOException {
                String s = StringDeserializer.instance.deserialize(p, c);
                return s != null && BRANCO.matcher(s).matches() ? "" : s;
            }
        });
    }

    /** Recusa corpos JSON desproporcionais antes de materializá-los em memória. */
    @Bean
    Jackson2ObjectMapperBuilderCustomizer limitesJson() {
        return b -> b.postConfigurer(m -> m.getFactory().setStreamReadConstraints(
            StreamReadConstraints.builder().maxDocumentLength(1_000_000).maxStringLength(100_000).maxNestingDepth(50).build()));
    }
}
