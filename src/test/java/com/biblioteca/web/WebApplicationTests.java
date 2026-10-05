package com.biblioteca.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * La prueba más básica: que la aplicación arranque completa.
 * Si pasa, significa que la conexión a PostgreSQL funciona, que las 14 entidades coinciden con las tablas
 * (ddl-auto=validate) y que todas las consultas de los repositorios están bien escritas.
 *
 * Usa las mismas propiedades que ReglasDeNegocioTests para que Spring levante la aplicación una sola vez.
 */
@SpringBootTest(properties = {
        "app.tareas.inicio-ms=86400000",       // las tareas automáticas no arrancan durante las pruebas
        "app.semilla.activa=false",
        "spring.jpa.show-sql=false"
})
class WebApplicationTests {

    @Test
    @DisplayName("La aplicación arranca: conexión, entidades y consultas correctas")
    void contextLoads() {
    }
}
