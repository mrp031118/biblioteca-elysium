package com.biblioteca.web.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Conecta TurnoInterceptor a todo el espacio de recepción, menos a la propia página de aviso. */
@Configuration
public class TurnoWebConfig implements WebMvcConfigurer {

    private final TurnoInterceptor turnoInterceptor;

    public TurnoWebConfig(TurnoInterceptor turnoInterceptor) {
        this.turnoInterceptor = turnoInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(turnoInterceptor)
                .addPathPatterns("/recepcion", "/recepcion/**")
                .excludePathPatterns(TurnoInterceptor.PAGINA_AVISO);
    }
}
