package com.biblioteca.web.service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.AdminCatalogoDto.Resultado;
import com.biblioteca.web.dto.AdminEquipoDto.Cuenta;
import com.biblioteca.web.dto.AdminEquipoDto.ResumenCuentas;
import com.biblioteca.web.entity.Multa;
import com.biblioteca.web.entity.Prestamo;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.MultaRepository;
import com.biblioteca.web.repository.PrestamoRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.tareas.ReglasAutomaticasService;

/**
 * Supervisión de cuentas de lectores (Administrador).
 *
 *  - Desbloquear: BLOQUEADO o BLOQUEADO_PERMANENTE → ACTIVO. Es la ÚNICA forma de levantar un bloqueo permanente
 *    (documento, regla "Bloqueo de cuenta"). Solo se permite si el lector ya no debe nada y no retiene un libro
 *    con 3 días de retraso o más: si no, la tarea automática lo volvería a bloquear esa misma noche.
 *    Opcionalmente se "perdona el historial" (veces_bloqueado = 0): su próximo bloqueo volverá a ser temporal.
 *  - Bloquear: ACTIVO → BLOQUEADO_PERMANENTE (sanción manual; solo el administrador la levanta).
 *  - Desactivar / reactivar: baja lógica (INACTIVO no puede iniciar sesión). Los usuarios nunca se borran.
 *    Solo se desactiva una cuenta ACTIVO sin préstamos abiertos ni deudas, para no esconder un libro o una multa.
 */
@Service
@Transactional(readOnly = true)
public class AdminCuentasService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d MMM yyyy", ES);

    private final UsuarioRepository usuarios;
    private final PrestamoRepository prestamos;
    private final MultaRepository multas;
    private final VentanillaApoyo apoyo;

    public AdminCuentasService(UsuarioRepository usuarios, PrestamoRepository prestamos, MultaRepository multas,
                               VentanillaApoyo apoyo) {
        this.usuarios = usuarios;
        this.prestamos = prestamos;
        this.multas = multas;
        this.apoyo = apoyo;
    }

    public ResumenCuentas resumen() {
        return new ResumenCuentas(
                usuarios.findByRolesNombre(Rol.Nombre.LECTOR).size(),
                (int) usuarios.contarConRolYEstado(Rol.Nombre.LECTOR, Usuario.Estado.ACTIVO),
                (int) usuarios.contarConRolYEstado(Rol.Nombre.LECTOR, Usuario.Estado.BLOQUEADO),
                (int) usuarios.contarConRolYEstado(Rol.Nombre.LECTOR, Usuario.Estado.BLOQUEADO_PERMANENTE),
                (int) usuarios.contarConRolYEstado(Rol.Nombre.LECTOR, Usuario.Estado.INACTIVO));
    }

    /**
     * Lectores, filtrados por estado (null = todos) y por texto (nombre, DNI, correo o N° de lector).
     * Primero las cuentas bloqueadas, luego las que deben, luego por nombre.
     */
    public List<Cuenta> cuentas(String q, String estado) {
        // Deuda y préstamos de TODOS los lectores en dos consultas (y no una por lector)
        Map<Long, BigDecimal> deuda = new HashMap<>();
        Set<Long> prestamosConMulta = new HashSet<>();
        for (Multa m : multas.findConLectorByEstado(Multa.Estado.PENDIENTE)) {
            deuda.merge(m.getPrestamo().getUsuario().getId(), m.getMonto(), BigDecimal::add);
            prestamosConMulta.add(m.getPrestamo().getId());
        }
        Map<Long, int[]> abiertos = new HashMap<>();                     // [abiertos, con retraso, máximo de días]
        for (Prestamo p : prestamos.findConTodoByEstadoIn(VentanillaApoyo.PRESTAMO_ABIERTO)) {
            Long id = p.getUsuario().getId();
            int dias = VentanillaApoyo.diasRetraso(p);
            int[] c = abiertos.computeIfAbsent(id, k -> new int[3]);
            c[0]++;
            if (dias > 0) {
                c[1]++;
                c[2] = Math.max(c[2], dias);
                if (!prestamosConMulta.contains(p.getId())) {               // su multa sigue subiendo S/ 4 por día
                    deuda.merge(id, VentanillaApoyo.MULTA_POR_DIA.multiply(BigDecimal.valueOf(dias)), BigDecimal::add);
                }
            }
        }

        String filtro = CatalogoService.normalizar(q);
        Usuario.Estado e = estado(estado);
        List<Cuenta> lista = new ArrayList<>();
        for (Usuario u : usuarios.findByRolesNombre(Rol.Nombre.LECTOR)) {
            if (e != null && u.getEstado() != e) {
                continue;
            }
            String numero = u.getCodigoQr() != null ? u.getCodigoQr() : LectorService.numeroLector(u.getFechaRegistro(), u.getId());
            if (!filtro.isEmpty()) {
                String texto = CatalogoService.normalizar(u.getNombres() + " " + u.getApellidos() + " " + u.getDni()
                        + " " + u.getCorreo() + " " + numero);
                if (!texto.contains(filtro)) {
                    continue;
                }
            }
            int[] c = abiertos.getOrDefault(u.getId(), new int[3]);
            boolean personal = u.getRoles().stream().anyMatch(r -> r.getNombre() != Rol.Nombre.LECTOR);
            lista.add(new Cuenta(u.getId(), VentanillaApoyo.nombre(u), VentanillaApoyo.iniciales(u), numero, u.getDni(),
                    u.getCorreo(), u.getTelefono(), u.getEstado().name(), u.getVecesBloqueado(), c[0], c[1], c[2],
                    deuda.getOrDefault(u.getId(), BigDecimal.ZERO).setScale(2),
                    u.getFechaRegistro().format(FECHA).replace(".", ""), personal));
        }
        lista.sort(Comparator.comparingInt((Cuenta c) -> orden(c.estado()))
                .thenComparing(Comparator.comparing(Cuenta::deuda).reversed())
                .thenComparing(Cuenta::nombre, String.CASE_INSENSITIVE_ORDER));
        return lista;
    }

    /** Levanta un bloqueo (temporal o permanente). perdonar = reinicia veces_bloqueado a 0. */
    @Transactional
    public Resultado desbloquear(Long id, boolean perdonar) {
        Usuario u = usuarios.bloquearPorId(id).orElse(null);
        if (u == null) return err("La cuenta ya no existe.");
        if (u.getEstado() != Usuario.Estado.BLOQUEADO && u.getEstado() != Usuario.Estado.BLOQUEADO_PERMANENTE) {
            return err("La cuenta de " + VentanillaApoyo.nombre(u) + " no está bloqueada.");
        }
        String pendiente = pendientes(u);
        if (pendiente != null) {
            return err("Aún no se puede desbloquear a " + VentanillaApoyo.nombre(u) + ": " + pendiente
                    + ". Cuando lo regularice en ventanilla, vuelve a intentarlo.");
        }
        boolean eraPermanente = u.getEstado() == Usuario.Estado.BLOQUEADO_PERMANENTE;
        u.setEstado(Usuario.Estado.ACTIVO);
        if (perdonar) {
            u.setVecesBloqueado(0);
        }
        String aviso = perdonar ? " Se reinició su historial: un próximo retraso lo bloqueará solo temporalmente."
                : (u.getVecesBloqueado() >= 1 ? " Ojo: si vuelve a atrasarse 3 días, el bloqueo será permanente." : "");
        return ok("Se levantó el bloqueo" + (eraPermanente ? " permanente" : "") + " de " + VentanillaApoyo.nombre(u)
                + ". Ya puede pedir préstamos." + aviso);
    }

    /** Sanción manual: la cuenta pasa a BLOQUEADO_PERMANENTE. */
    @Transactional
    public Resultado bloquear(Long id) {
        Usuario u = usuarios.bloquearPorId(id).orElse(null);
        if (u == null) return err("La cuenta ya no existe.");
        if (u.getEstado() == Usuario.Estado.BLOQUEADO_PERMANENTE) {
            return err("La cuenta de " + VentanillaApoyo.nombre(u) + " ya tiene un bloqueo permanente.");
        }
        if (u.getEstado() == Usuario.Estado.INACTIVO) {
            return err("La cuenta de " + VentanillaApoyo.nombre(u) + " está desactivada.");
        }
        u.setEstado(Usuario.Estado.BLOQUEADO_PERMANENTE);
        u.setVecesBloqueado(u.getVecesBloqueado() + 1);
        return ok("Se bloqueó de forma permanente la cuenta de " + VentanillaApoyo.nombre(u)
                + ". No podrá pedir préstamos ni reservar hasta que un administrador la desbloquee.");
    }

    /** Baja lógica: ACTIVO ↔ INACTIVO. */
    @Transactional
    public Resultado cambiarActivacion(Long id) {
        Usuario u = usuarios.bloquearPorId(id).orElse(null);
        if (u == null) return err("La cuenta ya no existe.");
        if (u.getEstado() == Usuario.Estado.INACTIVO) {
            u.setEstado(Usuario.Estado.ACTIVO);
            return ok("La cuenta de " + VentanillaApoyo.nombre(u) + " está activa otra vez.");
        }
        if (u.getEstado() != Usuario.Estado.ACTIVO) {
            return err("Una cuenta bloqueada no se desactiva: primero resuelve el bloqueo.");
        }
        if (u.getRoles().stream().anyMatch(r -> r.getNombre() != Rol.Nombre.LECTOR)) {
            return err(VentanillaApoyo.nombre(u) + " es parte del personal: desactívalo desde Gestión de personal.");
        }
        String pendiente = pendientes(u);
        if (pendiente == null && prestamos.countByUsuarioIdAndEstadoIn(u.getId(), VentanillaApoyo.PRESTAMO_ABIERTO) > 0) {
            pendiente = "tiene libros prestados";
        }
        if (pendiente != null) {
            return err("No se puede desactivar a " + VentanillaApoyo.nombre(u) + ": " + pendiente + ".");
        }
        u.setEstado(Usuario.Estado.INACTIVO);
        return ok("Se desactivó la cuenta de " + VentanillaApoyo.nombre(u) + ". Su historial se conserva y puedes reactivarla cuando quieras.");
    }

    /** null si está al día; si no, qué le falta ("debe S/ 12.00 y retiene 1 libro con 3 días de retraso o más"). */
    private String pendientes(Usuario u) {
        BigDecimal debe = apoyo.deuda(u.getId());
        long retenidos = prestamos.findByUsuarioIdAndEstadoIn(u.getId(), VentanillaApoyo.PRESTAMO_ABIERTO).stream()
                .filter(p -> VentanillaApoyo.diasRetraso(p) >= ReglasAutomaticasService.DIAS_BLOQUEO).count();
        List<String> partes = new ArrayList<>();
        if (debe.signum() > 0) {
            partes.add("debe S/ " + debe.setScale(2));
        }
        if (retenidos > 0) {
            partes.add("retiene " + retenidos + (retenidos == 1 ? " libro" : " libros") + " con 3 días de retraso o más");
        }
        return partes.isEmpty() ? null : String.join(" y ", partes);
    }

    private static Usuario.Estado estado(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return Usuario.Estado.valueOf(valor);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static int orden(String estado) {
        return switch (estado) {
            case "BLOQUEADO_PERMANENTE" -> 0;
            case "BLOQUEADO" -> 1;
            case "ACTIVO" -> 2;
            default -> 3;
        };
    }

    private static Resultado ok(String m) {
        return new Resultado(true, m);
    }

    private static Resultado err(String m) {
        return new Resultado(false, m);
    }
}
