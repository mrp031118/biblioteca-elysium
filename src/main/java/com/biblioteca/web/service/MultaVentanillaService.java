package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.biblioteca.web.dto.CobroMultaRegistradoDto;
import com.biblioteca.web.dto.DeudorMultaDto;
import com.biblioteca.web.dto.DetalleLectorMultaDto;
import com.biblioteca.web.dto.MultaPendienteDto;
import com.biblioteca.web.dto.ResumenMultasDto;

/**
 * Multas en ventanilla (VERSIÓN CON DATOS DE PRUEBA, sin base de datos).
 * Los datos viven en memoria y se reinician al reiniciar la aplicación.
 * Cuando exista la BD, solo hay que reemplazar el cuerpo de los métodos públicos; la firma y los DTOs se mantienen.
 *
 * Datos de prueba para buscar:  72589631 (bloqueada por multa) · 73456789 (con deuda, activa)
 *                               70123456 (bloqueo administrativo) · 74861230 (al día, con historial)
 */
@Service
public class MultaVentanillaService {

    public static final BigDecimal TARIFA_DIA = new BigDecimal("4.00");
    public static final int DIAS_BLOQUEO = 3;
    private static final String RECEPCIONISTA = "Recepción";   // luego: la recepcionista autenticada

    private static final Locale ES = new Locale("es", "PE");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d MMM yyyy", ES);
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", ES);

    /** ok + mensaje de error, o el cobro realizado. */
    public record Resultado(boolean ok, String mensaje, CobroMultaRegistradoDto cobro) {
    }

    // ----------------------------------------------------------- datos de prueba
    private static class LectorSim {
        final long id; final String nombre, numero, dni;
        boolean bloqueado; String motivo;   // "MULTA" | "ADMINISTRATIVO"
        LectorSim(long id, String nombre, String numero, String dni, boolean bloqueado, String motivo) {
            this.id = id; this.nombre = nombre; this.numero = numero; this.dni = dni;
            this.bloqueado = bloqueado; this.motivo = motivo;
        }
    }

    private static class MultaSim {
        final long id, lectorId; final String titulo, autor, codigo;
        final LocalDate vence, devuelto; final int dias; final BigDecimal monto;
        boolean pagada; String cobradoPor; LocalDateTime cobradoEn;
        MultaSim(long id, long lectorId, String titulo, String autor, String codigo, LocalDate vence, LocalDate devuelto, int dias) {
            this.id = id; this.lectorId = lectorId; this.titulo = titulo; this.autor = autor; this.codigo = codigo;
            this.vence = vence; this.devuelto = devuelto; this.dias = dias;
            this.monto = TARIFA_DIA.multiply(BigDecimal.valueOf(dias));
        }
    }

    private final List<LectorSim> lectores = new ArrayList<>();
    private final List<MultaSim> multas = new ArrayList<>();

    public MultaVentanillaService() {
        LocalDate hoy = LocalDate.now();

        lectores.add(new LectorSim(1, "Lucía Ramos", "BN-2024-03310", "72589631", true, "MULTA"));
        lectores.add(new LectorSim(2, "Andrea Torres", "BN-2024-01177", "73456789", false, null));
        lectores.add(new LectorSim(3, "Carlos Mendoza", "BN-2024-02045", "70123456", true, "ADMINISTRATIVO"));
        lectores.add(new LectorSim(4, "Valeria Quispe", "BN-2024-04002", "74861230", false, null));

        multas.add(sim(1, 1, "La ciudad y los perros", "Mario Vargas Llosa", "LB-0412", hoy.minusDays(1), 4));
        multas.add(sim(2, 1, "Rayuela", "Julio Cortázar", "LB-0178", hoy.minusDays(2), 3));
        multas.add(sim(3, 2, "Conversación en La Catedral", "Mario Vargas Llosa", "LB-0533", hoy.minusDays(1), 2));
        multas.add(sim(4, 3, "Los ríos profundos", "José María Arguedas", "LB-0290", hoy.minusDays(3), 3));

        MultaSim cobrada = sim(5, 4, "Pedro Páramo", "Juan Rulfo", "LB-0096", hoy.minusDays(10), 2);
        cobrada.pagada = true;
        cobrada.cobradoPor = RECEPCIONISTA;
        cobrada.cobradoEn = LocalDateTime.now().minusDays(7).withHour(10).withMinute(15);
        multas.add(cobrada);
    }

    /** Crea una multa: devuelto hace 'hace' días y venció 'dias' días antes de la devolución. */
    private static MultaSim sim(long id, long lectorId, String titulo, String autor, String codigo, LocalDate devuelto, int dias) {
        return new MultaSim(id, lectorId, titulo, autor, codigo, devuelto.minusDays(dias), devuelto, dias);
    }

    // ------------------------------------------------------------------ resumen
    public synchronized ResumenMultasDto resumen() {
        LocalDate hoy = LocalDate.now();
        BigDecimal recaudado = multas.stream()
                .filter(m -> m.pagada && RECEPCIONISTA.equals(m.cobradoPor) && m.cobradoEn.toLocalDate().equals(hoy))
                .map(m -> m.monto).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<MultaSim> pend = multas.stream().filter(m -> !m.pagada).toList();
        BigDecimal montoPend = pend.stream().map(m -> m.monto).reduce(BigDecimal.ZERO, BigDecimal::add);
        int bloqueadas = (int) lectores.stream().filter(l -> l.bloqueado && "MULTA".equals(l.motivo)).count();
        return new ResumenMultasDto(recaudado, pend.size(), montoPend, bloqueadas);
    }

    // ------------------------------------------------------- lectores con deuda
    public synchronized List<DeudorMultaDto> deudores() {
        List<DeudorMultaDto> lista = new ArrayList<>();
        for (LectorSim l : lectores) {
            List<MultaSim> pend = pendientesDe(l.id);
            if (pend.isEmpty()) continue;
            BigDecimal total = pend.stream().map(m -> m.monto).reduce(BigDecimal.ZERO, BigDecimal::add);
            int max = pend.stream().mapToInt(m -> m.dias).max().orElse(0);
            lista.add(new DeudorMultaDto(l.id, l.nombre, l.numero, l.dni, l.bloqueado, pend.size(), total, max));
        }
        lista.sort(Comparator.comparing(DeudorMultaDto::total).reversed());
        return lista;
    }

    // ---------------------------------------------------------------- búsqueda
    /** Busca por DNI o N° de lector (sin distinguir mayúsculas). */
    public synchronized Optional<DetalleLectorMultaDto> buscar(String texto) {
        String q = texto == null ? "" : texto.trim();
        if (q.isEmpty()) return Optional.empty();

        return lectores.stream()
                .filter(l -> l.dni.equals(q) || l.numero.equalsIgnoreCase(q))
                .findFirst()
                .map(l -> {
                    List<MultaPendienteDto> pend = pendientesDe(l.id).stream().map(this::aDto).toList();
                    BigDecimal total = pend.stream().map(MultaPendienteDto::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
                    List<MultaPendienteDto> hist = multas.stream()
                            .filter(m -> m.lectorId == l.id && m.pagada)
                            .sorted(Comparator.comparing((MultaSim m) -> m.cobradoEn).reversed())
                            .limit(10).map(this::aDto).toList();
                    return new DetalleLectorMultaDto(l.id, l.nombre, l.numero, l.dni, l.bloqueado,
                            l.bloqueado && "MULTA".equals(l.motivo), total, pend, hist);
                });
    }

    // ------------------------------------------------------------------- cobro
    /**
     * Cobra TODAS las multas pendientes del lector (pago total) y, si estaba bloqueado por multa, lo reactiva.
     * montoMostrado es lo que vio la recepcionista al confirmar: si cambió, no se cobra.
     */
    public synchronized Resultado cobrar(Long lectorId, BigDecimal montoMostrado) {
        LectorSim l = lectores.stream().filter(x -> x.id == lectorId).findFirst().orElse(null);
        if (l == null) return error("No se encontró al lector.");

        List<MultaSim> pend = pendientesDe(l.id);
        if (pend.isEmpty()) return error("Este lector no tiene multas pendientes (quizá ya se cobraron).");

        BigDecimal total = pend.stream().map(m -> m.monto).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (montoMostrado == null || total.compareTo(montoMostrado) != 0) {
            return error("El monto adeudado cambió desde que abriste la confirmación. Revisa la deuda e inténtalo de nuevo.");
        }

        LocalDateTime ahora = LocalDateTime.now();
        for (MultaSim m : pend) {
            m.pagada = true;
            m.cobradoPor = RECEPCIONISTA;
            m.cobradoEn = ahora;
        }

        boolean desbloqueada = false;
        String aviso = null;
        if (l.bloqueado && "MULTA".equals(l.motivo)) {
            l.bloqueado = false;
            l.motivo = null;
            desbloqueada = true;
        } else if (l.bloqueado) {
            aviso = "La cuenta sigue bloqueada por una decisión administrativa. Solo el Administrador puede levantarla.";
        }

        return new Resultado(true, null, new CobroMultaRegistradoDto(l.nombre, l.numero, total, pend.size(),
                desbloqueada, RECEPCIONISTA, fechaHora(ahora), aviso));
    }

    // ------------------------------------------------------------------ helpers
    private List<MultaSim> pendientesDe(long lectorId) {
        return multas.stream().filter(m -> m.lectorId == lectorId && !m.pagada)
                .sorted(Comparator.comparing((MultaSim m) -> m.vence)).toList();
    }

    private MultaPendienteDto aDto(MultaSim m) {
        return new MultaPendienteDto(m.id, m.titulo, m.autor, m.codigo, fecha(m.vence), fecha(m.devuelto),
                m.dias, m.monto, m.cobradoPor, m.cobradoEn == null ? null : fechaHora(m.cobradoEn));
    }

    private Resultado error(String msg) {
        return new Resultado(false, msg, null);
    }

    private static String fecha(LocalDate d) {
        return FECHA.format(d).replace(".", "");
    }

    private static String fechaHora(LocalDateTime d) {
        return FECHA_HORA.format(d).replace(".", "");
    }
}