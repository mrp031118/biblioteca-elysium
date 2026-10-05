package com.biblioteca.web.tareas;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enciende las tareas programadas (@Scheduled). Sin esta clase, TareasProgramadas no se ejecutaría nunca. */
@Configuration
@EnableScheduling
public class TareasConfig {
}
