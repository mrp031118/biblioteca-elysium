package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.PrestamoListaDto;
import com.biblioteca.web.dto.ResumenPrestamosDto;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;

/**
 * Consulta de préstamos en ventanilla (SOLO LECTURA): todos los préstamos de la biblioteca,
 * con buscador por lector o por libro y filtros por estado.
 * Para registrar un préstamo o una devolución se usan las pantallas de Préstamos y Devoluciones.
 */
@Service
@Transactional(readOnly = true)
public class PrestamosConsultaService {

    private static final int DIAS_AVISO = 2;              // "Por vencer" = vence hoy o en los próximos 2 días
    private static final int MAX_DEVUELTOS = 100;         // de los ya devueltos se muestran los 100 más recientes
    private static final List<Prestamo.Estado> ABIERTO = VentanillaApoyo.PRESTAMO_ABIERTO;

    private final PrestamoRepository prestamos;
    private final MultaRepository multas;

    public PrestamosConsultaService(PrestamoRepository prestamos, MultaRepository multas) {
        this.prestamos = prestamos;
        this.multas = multas;
    }

    public ResumenPrestamosDto resumen() {
        LocalDate hoy = LocalDate.now();
        return new ResumenPrestamosDto(
                (int) prestamos.countByEstadoIn(ABIERTO),
                (int) prestamos.countByEstadoInAndFechaLimiteBefore(ABIERTO, hoy),
                (int) prestamos.countByEstadoInAndFechaLimiteBetween(ABIERTO, hoy, hoy.plusDays(DIAS_AVISO)),
                (int) prestamos.countByEstadoAndFechaDevolucion(Prestamo.Estado.DEVUELTO, hoy));
    }

    /**
     * q busca en el lector (nombre, DNI, N° de lector) y en el libro (título, código de barras).
     * filtro: null o ABIERTOS (sin devolver) | VENCIDOS | POR_VENCER | DEVUELTOS | TODOS.
     * Orden: primero lo más urgente (lo que venció hace más tiempo); los devueltos, del más reciente al más antiguo.
     */
    public List<PrestamoListaDto> lista(String q, String filtro) {
        String f = filtro == null || filtro.isBlank() ? "ABIERTOS" : filtro;
        String texto = CatalogoService.normalizar(q);
        LocalDate hoy = LocalDate.now();

        List<PrestamoListaDto> filas = new ArrayList<>();
        if (!"DEVUELTOS".equals(f)) {
            prestamos.findParaListaByEstadoIn(ABIERTO).stream()
                    .sorted(Comparator.comparing(Prestamo::getFechaLimite))
                    .map(p -> abierto(p, hoy))
                    .filter(d -> switch (f) {
                        case "VENCIDOS" -> "VENCIDO".equals(d.estado());
                        case "POR_VENCER" -> "POR_VENCER".equals(d.estado());
                        default -> true;
                    })
                    .forEach(filas::add);
        }
        if ("DEVUELTOS".equals(f) || "TODOS".equals(f)) {
            Map<Long, Multa> multaDe = new HashMap<>();
            for (Multa m : multas.findAll()) {
                multaDe.put(m.getPrestamo().getId(), m);
            }
            prestamos.findTop100ByEstadoOrderByDevueltoEnDesc(Prestamo.Estado.DEVUELTO).stream()
                    .limit(MAX_DEVUELTOS)
                    .map(p -> devuelto(p, multaDe.get(p.getId())))
                    .forEach(filas::add);
        }

        return filas.stream()
                .filter(d -> texto.isEmpty() || CatalogoService.normalizar(d.lector() + " " + d.dni() + " "
                        + d.numeroLector() + " " + d.titulo() + " " + d.codigoEjemplar()).contains(texto))
                .toList();
    }

    // ------------------------------------------------------------------ helpers
    private PrestamoListaDto abierto(Prestamo p, LocalDate hoy) {
        long faltan = ChronoUnit.DAYS.between(hoy, p.getFechaLimite());
        String estado = faltan < 0 ? "VENCIDO" : (faltan <= DIAS_AVISO ? "POR_VENCER" : "EN_PLAZO");
        int dias = (int) Math.abs(faltan);
        BigDecimal multa = faltan < 0 ? VentanillaApoyo.MULTA_POR_DIA.multiply(BigDecimal.valueOf(dias)) : BigDecimal.ZERO;
        return fila(p, estado, dias, multa, "", p.getEntregadoPor());
    }

    private PrestamoListaDto devuelto(Prestamo p, Multa m) {
        return fila(p, "DEVUELTO", m == null ? 0 : m.getDiasRetraso(), m == null ? BigDecimal.ZERO : m.getMonto(),
                p.getFechaDevolucion() == null ? "" : VentanillaApoyo.fecha(p.getFechaDevolucion()), p.getRecibidoPor());
    }

    private PrestamoListaDto fila(Prestamo p, String estado, int dias, BigDecimal multa, String devolucion, Usuario atendio) {
        Usuario u = p.getUsuario();
        String numero = u.getCodigoQr() != null ? u.getCodigoQr() : LectorService.numeroLector(u.getFechaRegistro(), u.getId());
        return new PrestamoListaDto(p.getId(), p.getEjemplar().getLibro().getTitulo(), p.getEjemplar().getCodigoBarras(),
                u.getId(), VentanillaApoyo.nombre(u), numero, u.getDni(),
                VentanillaApoyo.fecha(p.getFechaPrestamo()), VentanillaApoyo.fecha(p.getFechaLimite()), devolucion,
                estado, dias, multa.setScale(2), atendio == null ? "" : VentanillaApoyo.nombre(atendio));
    }
}
