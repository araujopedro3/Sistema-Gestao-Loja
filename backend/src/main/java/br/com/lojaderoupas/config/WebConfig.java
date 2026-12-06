package br.com.lojaderoupas.config;

import java.io.IOException;
import java.time.Duration;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/** Em produção o frontend compilado é servido pelo próprio backend (mesma origem). */
@Configuration
class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registro) {
        registro.addResourceHandler("/assets/**").addResourceLocations("classpath:/static/assets/")
            .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registro.addResourceHandler("/**").addResourceLocations("classpath:/static/").setCacheControl(CacheControl.noCache())
            .resourceChain(false).addResolver(new PathResourceResolver() {
                @Override
                protected Resource getResource(String caminho, Resource local) throws IOException {
                    Resource r = super.getResource(caminho, local);
                    if (r != null) return r;
                    // Rotas do navegador (sem extensão) caem no index.html; /api e arquivos inexistentes são 404.
                    if (caminho.startsWith("api/") || caminho.contains(".")) return null;
                    Resource index = new ClassPathResource("/static/index.html");
                    return index.exists() ? index : null;
                }
            });
    }
}
