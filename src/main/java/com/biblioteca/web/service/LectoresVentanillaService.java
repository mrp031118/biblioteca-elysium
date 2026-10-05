package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.LectorConsultaDto;
import com.biblioteca.web.dto.PrestamoConsultaDto;
import com.biblioteca.web.dto.ReservaConsultaDto;
import com.biblioteca.web.dto.ResumenLectoresDto;

/**
 * Consulta de lectores en ventanilla (SOLO LECTURA, datos de prueba sin base de
 * datos).
 * La recepcionista no crea ni bloquea cuentas: solo consulta. El bloqueo
 * permanente lo levanta el Administrador.
 * Los datos coinciden con los de Multas (mismos DNI): 72589631, 73456789,
 * 70123456.
 * Estados del modelo: ACTIVO | BLOQUEADO | BLOQUEADO_PERMANENTE | INACTIVO.
 */
@Service
public class LectoresVentanillaService {

        private static final Locale ES = new Locale("es", "PE");
        private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d MMM yyyy", ES);

        private final List<LectorConsultaDto> lectores;

        public LectoresVentanillaService() {
                LocalDate hoy = LocalDate.now();
                lectores = List.of(
                                lector(1, "Lucía Ramos", "BN-2024-03310", "72589631", "lucia.ramos@correo.pe",
                                                "987654321", "BLOQUEADO", 1,
                                                hoy.minusMonths(14), "28.00", List.of(), List.of()),
                                lector(2, "Andrea Torres", "BN-2024-01177", "73456789", "andrea.torres@correo.pe",
                                                "956123478", "ACTIVO", 0,
                                                hoy.minusMonths(20), "8.00",
                                                List.of(prestamo("Pedro Páramo", "Juan Rulfo", "LB-0096", hoy, 5, 7)),
                                                List.of(new ReservaConsultaDto("Rayuela", "Julio Cortázar", "EN_COLA",
                                                                1, null))),
                                lector(3, "Carlos Mendoza", "BN-2024-02045", "70123456", "carlos.mendoza@correo.pe",
                                                "945871236", "BLOQUEADO_PERMANENTE", 2,
                                                hoy.minusMonths(30), "12.00", List.of(), List.of()),
                                lector(4, "Valeria Quispe", "BN-2024-04002", "74861230", "valeria.quispe@correo.pe",
                                                "932145678", "ACTIVO", 0,
                                                hoy.minusMonths(8), "0.00",
                                                List.of(prestamo("La ciudad y los perros", "Mario Vargas Llosa",
                                                                "LB-0413", hoy, 10, 21),
                                                                prestamo("Los ríos profundos", "José María Arguedas",
                                                                                "LB-0290", hoy, 12, 14),
                                                                prestamo("Rayuela", "Julio Cortázar", "LB-0178", hoy, 3,
                                                                                21)),
                                                List.of()),
                                lector(5, "Diego Fernández", "BN-2024-05110", "76543210", "diego.fernandez@correo.pe",
                                                "921987654", "ACTIVO", 0,
                                                hoy.minusMonths(3), "0.00",
                                                List.of(prestamo("Los ríos profundos", "José María Arguedas", "LB-0291",
                                                                hoy, 16, 14)),
                                                List.of(new ReservaConsultaDto("Rayuela", "Julio Cortázar", "EN_COLA",
                                                                2, null))),
                                lector(6, "Rosa Huamán", "BN-2024-00890", "71234567", "rosa.huaman@correo.pe",
                                                "918273645", "INACTIVO", 0,
                                                hoy.minusMonths(40), "0.00", List.of(), List.of()));
        }

        public ResumenLectoresDto resumen() {
                return new ResumenLectoresDto(
                                lectores.size(),
                                (int) lectores.stream().filter(l -> "ACTIVO".equals(l.estado())).count(),
                                (int) lectores.stream().filter(LectorConsultaDto::bloqueado).count(),
                                (int) lectores.stream().filter(LectorConsultaDto::tieneDeuda).count());
        }

        /**
         * q busca en nombre, DNI, N° de lector y correo. estado: ACTIVO | BLOQUEADOS |
         * INACTIVO | null (todos).
         */
        public List<LectorConsultaDto> lectores(String q, String estado) {
                String t = q == null ? "" : q.trim().toLowerCase(ES);
                return lectores.stream()
                                .filter(l -> estado == null || estado.isBlank()
                                                || ("BLOQUEADOS".equals(estado) ? l.bloqueado()
                                                                : l.estado().equals(estado)))
                                .filter(l -> t.isEmpty() || l.nombre().toLowerCase(ES).contains(t)
                                                || l.dni().contains(t)
                                                || l.numeroLector().toLowerCase(ES).contains(t)
                                                || l.correo().toLowerCase(ES).contains(t))
                                .sorted(Comparator.comparing(LectorConsultaDto::nombre))
                                .toList();
        }

        public Optional<LectorConsultaDto> detalle(Long id) {
                return lectores.stream().filter(l -> l.id().equals(id)).findFirst();
        }

        // ------------------------------------------------------------------ helpers
        private static LectorConsultaDto lector(long id, String nombre, String numero, String dni, String correo,
                        String tel,
                        String estado, int veces, LocalDate desde, String multa,
                        List<PrestamoConsultaDto> prestamos, List<ReservaConsultaDto> reservas) {
                return new LectorConsultaDto(id, nombre, numero, dni, correo, tel, estado, veces,
                                prestamos.size(), // prestamosActivos
                                new BigDecimal(multa), // deuda
                                FECHA.format(desde).replace(".", ""), // registroTexto
                                prestamos, reservas);
        }

        /**
         * Préstamo hecho hace 'hace' días con plazo de 'plazo' días; si ya pasó el
         * límite queda VENCIDO.
         */
        private static PrestamoConsultaDto prestamo(String titulo, String autor, String codigo, LocalDate hoy, int hace,
                        int plazo) {
                LocalDate prestado = hoy.minusDays(hace);
                LocalDate limite = prestado.plusDays(plazo);
                int retraso = (int) Math.max(0, ChronoUnit.DAYS.between(limite, hoy));
                return new PrestamoConsultaDto(titulo, autor, codigo, FECHA.format(prestado).replace(".", ""),
                                FECHA.format(limite).replace(".", ""), retraso > 0 ? "VENCIDO" : "ACTIVO", retraso);
        }
}