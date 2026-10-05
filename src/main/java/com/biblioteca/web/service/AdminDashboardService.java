package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.AdminCatalogoDto.Stock;
import com.biblioteca.web.dto.AdminDashboardDto.EstadoCatalogo;
import com.biblioteca.web.dto.AdminDashboardDto.Kpis;
import com.biblioteca.web.dto.AdminDashboardDto.LibroSolicitado;
import com.biblioteca.web.dto.AdminDashboardDto.PuntoMes;
import com.biblioteca.web.dto.AdminDashboardDto.Recepcionista;
import com.biblioteca.web.dto.AdminDashboardDto.ResumenReportes;
import com.biblioteca.web.dto.AdminDashboardDto.Seccion;
import com.biblioteca.web.dto.AdminDashboardDto.Turno;

/**
 * Dashboard y reportes del Administrador (VERSIÓN CON DATOS DE PRUEBA, sin base de datos).
 * El estado del catálogo sale del catálogo de prueba del administrador; lo demás son cifras fijas coherentes con las demos
 * de Recepción (4 multas por S/ 48.00, 1 cuenta bloqueada por multa y 1 bloqueo permanente).
 * Con la BD cada método es una consulta agregada: prestamo (estado), reserva (EN_COLA), multa (PENDIENTE), usuario (estado),
 * y para el desempeño: prestamo.entregado_por / recibido_por, multa.cobrado_por, ejemplar.registrado_por + asignacion_turno.
 */
@Service
public class AdminDashboardService {

    private static final Locale ES = new Locale("es", "PE");

    private final AdminCatalogoService catalogo;

    public AdminDashboardService(AdminCatalogoService catalogo) {
        this.catalogo = catalogo;
    }

    // ================================================================ DASHBOARD
    public Kpis kpis() {
        Stock s = catalogo.stock();
        // préstamos activos = ejemplares prestados; vencidos, cola y bloqueos: cifras de prueba
        return new Kpis(s.prestados(), 2, 3, 1, new BigDecimal("48.00"), 4, 2, 1);
    }

    public EstadoCatalogo estadoCatalogo() {
        Stock s = catalogo.stock();
        int total = Math.max(1, s.total());
        int pctDisp = Math.round(s.disponibles() * 100f / total);
        int pctPrest = Math.round(s.prestados() * 100f / total);
        return new EstadoCatalogo(s.total(), s.disponibles(), s.prestados(), s.danados(), pctDisp, pctPrest);
    }

    /** Últimos 7 meses (el actual incluido). */
    public List<PuntoMes> actividad() {
        int[] prestamos = { 38, 45, 41, 52, 49, 61, 57 };
        int[] devoluciones = { 31, 40, 38, 47, 44, 55, 50 };
        int max = 0;
        for (int v : prestamos) max = Math.max(max, v);
        List<PuntoMes> puntos = new ArrayList<>();
        YearMonth mes = YearMonth.from(LocalDate.now()).minusMonths(6);
        for (int i = 0; i < 7; i++, mes = mes.plusMonths(1)) {
            String nombre = mes.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "");
            nombre = nombre.substring(0, 1).toUpperCase(ES) + nombre.substring(1);
            puntos.add(new PuntoMes(nombre, prestamos[i], devoluciones[i],
                    Math.round(prestamos[i] * 100f / max), Math.round(devoluciones[i] * 100f / max)));
        }
        return puntos;
    }

    public List<LibroSolicitado> masSolicitados(int cantidad) {
        List<LibroSolicitado> todos = List.of(
                new LibroSolicitado(1, "Cien años de soledad", "Gabriel García Márquez", 42, 1),
                new LibroSolicitado(2, "La ciudad y los perros", "Mario Vargas Llosa", 36, 3),
                new LibroSolicitado(3, "Historia de América Latina", "Tulio Halperín Donghi", 29, 4),
                new LibroSolicitado(4, "El laberinto de la soledad", "Octavio Paz", 24, 2),
                new LibroSolicitado(5, "Rayuela", "Julio Cortázar", 21, 4));
        return todos.subList(0, Math.min(cantidad, todos.size()));
    }

    // ================================================================= REPORTES
    public ResumenReportes resumenReportes() {
        List<PuntoMes> a = actividad();
        int actual = a.get(a.size() - 1).prestamos();
        int anterior = a.get(a.size() - 2).prestamos();
        double variacion = (actual - anterior) * 100.0 / anterior;
        PuntoMes ultimo = a.get(a.size() - 1);
        return new ResumenReportes(actual, String.format(ES, "%+.1f%% vs. mes anterior", variacion), 14, "+6.4% este mes",
                ultimo.devoluciones(), "91.4% a tiempo", 4);
    }

    /** Participación de cada sección (ubicacion.seccion) en los préstamos del período. */
    public List<Seccion> prestamosPorSeccion() {
        return List.of(new Seccion("Literatura", 46), new Seccion("Historia", 24), new Seccion("Ensayo", 16),
                new Seccion("Educación", 9), new Seccion("Ciencias", 5));
    }

    public List<Recepcionista> desempenoRecepcionistas() {
        return List.of(
                new Recepcionista("María Quispe", "Mañana", "Lun a Vie", 21, 18, 3, new BigDecimal("36.00"), 6),
                new Recepcionista("Luis Paredes", "Mañana", "Sáb y Dom", 9, 8, 1, new BigDecimal("8.00"), 2),
                new Recepcionista("Carla Núñez", "Tarde", "Lun a Vie", 19, 17, 2, new BigDecimal("20.00"), 4),
                new Recepcionista("Jorge Ríos", "Tarde", "Sáb y Dom", 8, 7, 0, BigDecimal.ZERO, 1));
    }

    /** Se arma sumando a las recepcionistas de cada turno (turno: MANANA 08:00-14:00, TARDE 14:00-20:00). */
    public List<Turno> desempenoTurnos() {
        Map<String, String> horarios = new LinkedHashMap<>();
        horarios.put("Mañana", "08:00 – 14:00");
        horarios.put("Tarde", "14:00 – 20:00");
        List<Recepcionista> personal = desempenoRecepcionistas();
        List<Turno> turnos = new ArrayList<>();
        horarios.forEach((nombre, horario) -> {
            List<Recepcionista> del = personal.stream().filter(r -> r.turno().equals(nombre)).toList();
            turnos.add(new Turno(nombre, horario, del.size(),
                    del.stream().mapToInt(Recepcionista::prestamos).sum(),
                    del.stream().mapToInt(Recepcionista::devoluciones).sum(),
                    del.stream().mapToInt(Recepcionista::multasCobradas).sum(),
                    del.stream().map(Recepcionista::montoCobrado).reduce(BigDecimal.ZERO, BigDecimal::add),
                    del.stream().mapToInt(Recepcionista::ejemplares).sum()));
        });
        return turnos;
    }
}