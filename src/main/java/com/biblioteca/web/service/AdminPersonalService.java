package com.biblioteca.web.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.biblioteca.web.dto.AdminCatalogoDto.Resultado;
import com.biblioteca.web.dto.AdminEquipoDto.Celda;
import com.biblioteca.web.dto.AdminEquipoDto.DiaFila;
import com.biblioteca.web.dto.AdminEquipoDto.Horario;
import com.biblioteca.web.dto.AdminEquipoDto.Persona;
import com.biblioteca.web.dto.AdminEquipoDto.PersonaForm;
import com.biblioteca.web.dto.AdminEquipoDto.ResumenPersonal;
import com.biblioteca.web.dto.AdminEquipoDto.TurnoFila;
import com.biblioteca.web.dto.RegistroDto;
import com.biblioteca.web.entity.AsignacionTurno;
import com.biblioteca.web.entity.Rol;
import com.biblioteca.web.entity.Turno;
import com.biblioteca.web.entity.Usuario;
import com.biblioteca.web.repository.AsignacionTurnoRepository;
import com.biblioteca.web.repository.RolRepository;
import com.biblioteca.web.repository.TurnoRepository;
import com.biblioteca.web.repository.UsuarioRepository;
import com.biblioteca.web.security.UsuarioActual;

/**
 * Gestión del equipo del Administrador: el personal (recepcionistas y administradores) y sus turnos.
 *
 * Personal:
 *  - Alta con contraseña inicial (BCrypt) y rol RECEPCIONISTA y/o ADMIN. Si la persona ya tiene cuenta de lector
 *    (mismo DNI y mismo correo), no se crea otra: se le agrega el rol.
 *  - Edición de datos y roles. Los usuarios nunca se borran: se desactivan (estado INACTIVO = no puede iniciar sesión).
 *  - Un administrador no puede quitarse su propio rol ADMIN ni desactivarse a sí mismo (para no quedarse fuera).
 *
 * Turnos:
 *  - Horas de cada turno (tabla turno).
 *  - Horario semanal de cada recepcionista (tabla asignacion_turno). Al cambiarlo NO se borra el historial:
 *    la asignación anterior se cierra con fecha_fin = ayer y la nueva empieza hoy.
 */
@Service
@Transactional(readOnly = true)
public class AdminPersonalService {

    private static final Locale ES = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d MMM yyyy", ES);
    private static final Pattern DNI = Pattern.compile("^[0-9]{8}$");
    private static final Pattern TELEFONO = Pattern.compile("^9[0-9]{8}$");
    private static final Pattern CORREO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern NOMBRE_TURNO = Pattern.compile("^[A-ZÑ_ ]{3,20}$");
    private static final Set<Rol.Nombre> ROLES_PERSONAL = EnumSet.of(Rol.Nombre.RECEPCIONISTA, Rol.Nombre.ADMIN);

    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final TurnoRepository turnos;
    private final AsignacionTurnoRepository asignaciones;
    private final RegistroService registro;
    private final PasswordEncoder encoder;
    private final UsuarioActual usuarioActual;

    public AdminPersonalService(UsuarioRepository usuarios, RolRepository roles, TurnoRepository turnos,
                                AsignacionTurnoRepository asignaciones, RegistroService registro,
                                PasswordEncoder encoder, UsuarioActual usuarioActual) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.turnos = turnos;
        this.asignaciones = asignaciones;
        this.registro = registro;
        this.encoder = encoder;
        this.usuarioActual = usuarioActual;
    }

    // ================================================================ PERSONAL
    /** Recepcionistas y administradores: primero los activos, luego por nombre. */
    public List<Persona> personal(String q) {
        Long yo = usuarioActual.principal().map(p -> p.getId()).orElse(-1L);
        Map<Long, List<AsignacionTurno>> horario = vigentesPorUsuario();
        String filtro = CatalogoService.normalizar(q == null ? "" : q.trim());

        List<Persona> lista = new ArrayList<>();
        for (Usuario u : usuarios.conAlgunRol(ROLES_PERSONAL)) {
            if (!filtro.isEmpty()) {
                String texto = CatalogoService.normalizar(u.getNombres() + " " + u.getApellidos() + " " + u.getDni() + " " + u.getCorreo());
                if (!texto.contains(filtro)) {
                    continue;
                }
            }
            Set<Rol.Nombre> suyos = nombresRol(u);
            List<AsignacionTurno> suyas = horario.getOrDefault(u.getId(), List.of());
            String turno = suyas.stream().map(AsignacionTurno::getTurno)
                    .sorted(Comparator.comparing(Turno::getHoraInicio))
                    .map(t -> EquipoApoyo.nombreTurno(t.getNombre())).distinct().collect(Collectors.joining(" / "));
            Set<AsignacionTurno.Dia> dias = EnumSet.noneOf(AsignacionTurno.Dia.class);
            suyas.forEach(a -> dias.add(a.getDiaSemana()));
            boolean recep = suyos.contains(Rol.Nombre.RECEPCIONISTA);

            lista.add(new Persona(u.getId(), VentanillaApoyo.nombre(u), u.getNombres(), u.getApellidos(),
                    VentanillaApoyo.iniciales(u), u.getDni(), u.getCorreo(), u.getTelefono(),
                    suyos.contains(Rol.Nombre.ADMIN), recep, suyos.contains(Rol.Nombre.LECTOR), u.getEstado().name(),
                    recep ? (turno.isEmpty() ? "Sin turno" : turno) : "—",
                    recep ? EquipoApoyo.diasTexto(dias) : "No atiende ventanilla",
                    u.getFechaRegistro().format(FECHA).replace(".", ""), u.getId().equals(yo)));
        }
        lista.sort(Comparator.comparing((Persona p) -> !p.activo()).thenComparing(Persona::nombre, String.CASE_INSENSITIVE_ORDER));
        return lista;
    }

    public ResumenPersonal resumenPersonal() {
        List<Persona> todos = personal(null);
        return new ResumenPersonal(todos.size(),
                (int) todos.stream().filter(p -> p.recepcionista() && p.activo()).count(),
                (int) todos.stream().filter(p -> p.admin() && p.activo()).count(),
                (int) todos.stream().filter(p -> !p.activo()).count());
    }

    /** Crea o edita (form.id vacío = crear). */
    @Transactional
    public Resultado guardarPersona(PersonaForm f) {
        String nombres = limpio(f.getNombres());
        String apellidos = limpio(f.getApellidos());
        String correo = limpio(f.getCorreo()).toLowerCase(Locale.ROOT);
        String telefono = limpio(f.getTelefono());
        String contrasena = f.getContrasena() == null ? "" : f.getContrasena();
        Set<Rol.Nombre> elegidos = rolesElegidos(f.getRoles());

        if (nombres.isEmpty() || apellidos.isEmpty()) return err("Escribe los nombres y los apellidos.");
        if (nombres.length() > 100 || apellidos.length() > 100) return err("Los nombres y apellidos admiten hasta 100 caracteres.");
        if (!CORREO.matcher(correo).matches() || correo.length() > 150) return err("Escribe un correo válido.");
        if (!TELEFONO.matcher(telefono).matches()) return err("El celular debe tener 9 dígitos y empezar con 9.");
        if (elegidos.isEmpty()) return err("Marca al menos un rol: Recepcionista o Administrador.");
        if (!contrasena.isEmpty() && (contrasena.length() < 6 || contrasena.length() > 72)) {
            return err("La contraseña debe tener entre 6 y 72 caracteres.");
        }

        if (f.getId() == null) {
            return crear(f, nombres, apellidos, correo, telefono, contrasena, elegidos);
        }
        return editar(f.getId(), nombres, apellidos, correo, telefono, contrasena, elegidos);
    }

    private Resultado crear(PersonaForm f, String nombres, String apellidos, String correo, String telefono,
                            String contrasena, Set<Rol.Nombre> elegidos) {
        String dni = limpio(f.getDni());
        if (!DNI.matcher(dni).matches()) return err("El DNI debe tener exactamente 8 dígitos.");

        Usuario porDni = usuarios.findByDni(dni).orElse(null);
        Usuario porCorreo = usuarios.findByCorreo(correo).orElse(null);

        // ¿Ya tiene cuenta (por ejemplo, de lector)? Con el mismo DNI y el mismo correo es la misma persona: se le agrega el rol.
        if (porDni != null || porCorreo != null) {
            if (porDni != null && porCorreo != null && porDni.getId().equals(porCorreo.getId())) {
                Set<Rol.Nombre> antes = nombresRol(porDni);
                for (Rol.Nombre r : elegidos) {
                    if (!antes.contains(r)) {
                        porDni.getRoles().add(rol(r));
                    }
                }
                return ok(VentanillaApoyo.nombre(porDni) + " ya tenía una cuenta: se le agregó el rol "
                        + rolesTexto(elegidos) + ". Entra con su misma contraseña.");
            }
            return err(porDni != null ? "Ya existe una cuenta con ese DNI (y otro correo). Revisa los datos."
                    : "Ya existe una cuenta con ese correo (y otro DNI). Revisa los datos.");
        }

        if (contrasena.isEmpty()) return err("Escribe una contraseña inicial (mínimo 6 caracteres).");

        RegistroDto dto = new RegistroDto();
        dto.setNombres(nombres);
        dto.setApellidos(apellidos);
        dto.setDni(dni);
        dto.setCorreo(correo);
        dto.setTelefono(telefono);
        dto.setContrasena(contrasena);
        Usuario nuevo = registro.crear(dto, elegidos.toArray(new Rol.Nombre[0]));
        String extra = elegidos.contains(Rol.Nombre.RECEPCIONISTA) ? " Asígnale su horario en Gestión de turnos." : "";
        return ok("Se creó la cuenta de " + VentanillaApoyo.nombre(nuevo) + " (" + rolesTexto(elegidos) + ")." + extra);
    }

    private Resultado editar(Long id, String nombres, String apellidos, String correo, String telefono,
                             String contrasena, Set<Rol.Nombre> elegidos) {
        Usuario u = usuarios.findById(id).orElse(null);
        if (u == null) return err("La persona ya no existe.");
        if (esYo(u) && !elegidos.contains(Rol.Nombre.ADMIN)) {
            return err("No puedes quitarte tu propio rol de Administrador.");
        }
        Usuario otro = usuarios.findByCorreo(correo).orElse(null);
        if (otro != null && !otro.getId().equals(u.getId())) return err("Ese correo ya lo usa otra cuenta.");

        u.setNombres(nombres);
        u.setApellidos(apellidos);
        u.setCorreo(correo);
        u.setTelefono(telefono);
        if (!contrasena.isEmpty()) {
            u.setPasswordHash(encoder.encode(contrasena));
        }
        // Roles de personal: quedan exactamente los marcados. El rol LECTOR (si lo tiene) no se toca.
        u.getRoles().removeIf(r -> ROLES_PERSONAL.contains(r.getNombre()) && !elegidos.contains(r.getNombre()));
        Set<Rol.Nombre> actuales = nombresRol(u);
        for (Rol.Nombre r : elegidos) {
            if (!actuales.contains(r)) {
                u.getRoles().add(rol(r));
            }
        }
        // Si deja de ser recepcionista, su horario se cierra hoy
        if (!elegidos.contains(Rol.Nombre.RECEPCIONISTA)) {
            cerrarHorario(u.getId());
        }
        String clave = contrasena.isEmpty() ? "" : " La contraseña nueva ya está activa.";
        return ok("Se guardaron los cambios de " + VentanillaApoyo.nombre(u) + "." + clave);
    }

    /** Desactiva (INACTIVO: no puede iniciar sesión) o vuelve a activar una cuenta del personal. */
    @Transactional
    public Resultado cambiarEstadoPersona(Long id) {
        Usuario u = usuarios.bloquearPorId(id).orElse(null);
        if (u == null) return err("La persona ya no existe.");
        if (esYo(u)) return err("No puedes desactivar tu propia cuenta.");
        if (u.getEstado() == Usuario.Estado.INACTIVO) {
            u.setEstado(Usuario.Estado.ACTIVO);
            return ok("La cuenta de " + VentanillaApoyo.nombre(u) + " está activa otra vez.");
        }
        if (u.getEstado() != Usuario.Estado.ACTIVO) {
            return err("La cuenta de " + VentanillaApoyo.nombre(u) + " está bloqueada como lector; revísala en Supervisión de cuentas.");
        }
        u.setEstado(Usuario.Estado.INACTIVO);
        cerrarHorario(u.getId());
        return ok("Se desactivó la cuenta de " + VentanillaApoyo.nombre(u) + ": ya no podrá iniciar sesión. Su historial se conserva.");
    }

    // ================================================================== TURNOS
    public List<TurnoFila> turnos() {
        Map<Long, List<AsignacionTurno>> horario = vigentesPorUsuario();
        List<TurnoFila> lista = new ArrayList<>();
        for (Turno t : turnos.findAllByOrderByHoraInicioAsc()) {
            int personas = (int) horario.values().stream()
                    .filter(s -> s.stream().anyMatch(a -> a.getTurno().getId().equals(t.getId()))).count();
            lista.add(new TurnoFila(t.getId(), EquipoApoyo.nombreTurno(t.getNombre()), t.getNombre(),
                    EquipoApoyo.hora(t.getHoraInicio()), EquipoApoyo.hora(t.getHoraFin()), EquipoApoyo.horario(t),
                    personas, asignaciones.countByTurnoId(t.getId()) > 0));
        }
        return lista;
    }

    @Transactional
    public Resultado guardarTurno(Long id, String nombre, String inicio, String fin) {
        String base = limpio(nombre).toUpperCase(ES).replace("Ñ", "N");
        if (!NOMBRE_TURNO.matcher(base).matches()) return err("El nombre del turno debe tener entre 3 y 20 letras (ej. NOCHE).");
        LocalTime hi;
        LocalTime hf;
        try {
            hi = LocalTime.parse(limpio(inicio));
            hf = LocalTime.parse(limpio(fin));
        } catch (DateTimeParseException e) {
            return err("Escribe las horas en formato HH:MM (ej. 08:00).");
        }
        if (!hi.isBefore(hf)) return err("La hora de inicio debe ser antes que la hora de fin.");

        Turno mismoNombre = turnos.findByNombreIgnoreCase(base).orElse(null);
        if (mismoNombre != null && !mismoNombre.getId().equals(id)) return err("Ya existe un turno con ese nombre.");

        // Dos turnos no se cruzan: así cada operación cae en un solo turno en los reportes
        for (Turno otro : turnos.findAll()) {
            if (!otro.getId().equals(id) && hi.isBefore(otro.getHoraFin()) && otro.getHoraInicio().isBefore(hf)) {
                return err("Ese horario se cruza con el turno " + EquipoApoyo.nombreTurno(otro.getNombre())
                        + " (" + EquipoApoyo.horario(otro) + ").");
            }
        }

        Turno t = id == null ? new Turno() : turnos.findById(id).orElse(null);
        if (t == null) return err("El turno ya no existe.");
        t.setNombre(base);
        t.setHoraInicio(hi);
        t.setHoraFin(hf);
        turnos.save(t);
        return ok("Turno " + EquipoApoyo.nombreTurno(base) + " guardado: " + EquipoApoyo.horario(t) + ".");
    }

    @Transactional
    public Resultado eliminarTurno(Long id) {
        Turno t = turnos.findById(id).orElse(null);
        if (t == null) return err("El turno ya no existe.");
        if (asignaciones.countByTurnoId(id) > 0) {
            return err("El turno " + EquipoApoyo.nombreTurno(t.getNombre())
                    + " tiene o tuvo personal asignado; no se puede eliminar (cambia sus horas si hace falta).");
        }
        turnos.delete(t);
        return ok("Se eliminó el turno " + EquipoApoyo.nombreTurno(t.getNombre()) + ".");
    }

    /** Lunes a domingo, para las filas del formulario de horario. */
    public List<DiaFila> diasSemana() {
        List<DiaFila> dias = new ArrayList<>();
        for (AsignacionTurno.Dia d : AsignacionTurno.Dia.values()) {
            dias.add(new DiaFila(d.name().toLowerCase(Locale.ROOT), EquipoApoyo.diaLargo(d)));
        }
        return dias;
    }

    /** Horario semanal de cada recepcionista activa. */
    public List<Horario> horarios() {
        Map<Long, List<AsignacionTurno>> vigentes = vigentesPorUsuario();
        List<Usuario> recepcionistas = new ArrayList<>(usuarios.findByRolesNombre(Rol.Nombre.RECEPCIONISTA));
        recepcionistas.removeIf(u -> u.getEstado() == Usuario.Estado.INACTIVO);
        recepcionistas.sort(Comparator.comparing(VentanillaApoyo::nombre, String.CASE_INSENSITIVE_ORDER));

        List<Horario> lista = new ArrayList<>();
        for (Usuario u : recepcionistas) {
            List<AsignacionTurno> suyas = vigentes.getOrDefault(u.getId(), List.of());
            List<Celda> celdas = new ArrayList<>();
            Map<String, String> porDia = new LinkedHashMap<>();
            Set<AsignacionTurno.Dia> conTurno = EnumSet.noneOf(AsignacionTurno.Dia.class);
            for (AsignacionTurno.Dia d : AsignacionTurno.Dia.values()) {
                List<Turno> delDia = suyas.stream().filter(a -> a.getDiaSemana() == d).map(AsignacionTurno::getTurno)
                        .sorted(Comparator.comparing(Turno::getHoraInicio)).toList();
                if (!delDia.isEmpty()) {
                    conTurno.add(d);
                }
                celdas.add(new Celda(d.name(), EquipoApoyo.diaCorto(d),
                        delDia.stream().map(t -> EquipoApoyo.nombreTurno(t.getNombre())).distinct().toList()));
                porDia.put(d.name(), delDia.stream().map(t -> String.valueOf(t.getId())).distinct().collect(Collectors.joining(",")));
            }
            lista.add(new Horario(u.getId(), VentanillaApoyo.nombre(u), VentanillaApoyo.iniciales(u), u.getEstado().name(),
                    EquipoApoyo.diasTexto(conTurno), celdas, porDia));
        }
        return lista;
    }

    /**
     * Guarda el horario semanal de una recepcionista.
     * elegidos: día ("LUNES"...) → ids de los turnos marcados ese día.
     */
    @Transactional
    public Resultado guardarHorario(Long usuarioId, Map<AsignacionTurno.Dia, Set<Long>> elegidos) {
        Usuario u = usuarios.findById(usuarioId).orElse(null);
        if (u == null) return err("La recepcionista ya no existe.");
        if (!nombresRol(u).contains(Rol.Nombre.RECEPCIONISTA)) return err(VentanillaApoyo.nombre(u) + " no tiene el rol de Recepcionista.");
        if (u.getEstado() == Usuario.Estado.INACTIVO) return err("La cuenta de " + VentanillaApoyo.nombre(u) + " está desactivada.");

        Map<Long, Turno> porId = new HashMap<>();
        turnos.findAll().forEach(t -> porId.put(t.getId(), t));
        for (Set<Long> ids : elegidos.values()) {
            for (Long id : ids) {
                if (!porId.containsKey(id)) return err("Uno de los turnos elegidos ya no existe. Recarga la página.");
            }
        }

        LocalDate hoy = LocalDate.now();
        List<AsignacionTurno> vigentes = asignaciones.findConTurnoByUsuarioId(usuarioId).stream()
                .filter(a -> EquipoApoyo.vigente(a, hoy)).toList();
        int cambios = 0;

        // 1) Lo que ya no está marcado se cierra (o se borra si empezaba hoy o más adelante: aún no tiene historia)
        for (AsignacionTurno a : vigentes) {
            Set<Long> delDia = elegidos.getOrDefault(a.getDiaSemana(), Set.of());
            if (!delDia.contains(a.getTurno().getId())) {
                if (!a.getFechaInicio().isBefore(hoy)) {
                    asignaciones.delete(a);
                } else {
                    a.setFechaFin(hoy.minusDays(1));
                }
                cambios++;
            }
        }
        // 2) Lo marcado que no existía se crea desde hoy
        for (Map.Entry<AsignacionTurno.Dia, Set<Long>> e : elegidos.entrySet()) {
            for (Long turnoId : e.getValue()) {
                boolean ya = vigentes.stream().anyMatch(a -> a.getDiaSemana() == e.getKey() && a.getTurno().getId().equals(turnoId));
                if (!ya) {
                    AsignacionTurno nueva = new AsignacionTurno();
                    nueva.setUsuario(u);
                    nueva.setTurno(porId.get(turnoId));
                    nueva.setDiaSemana(e.getKey());
                    nueva.setFechaInicio(hoy);
                    asignaciones.save(nueva);
                    cambios++;
                }
            }
        }
        if (cambios == 0) {
            return ok("El horario de " + VentanillaApoyo.nombre(u) + " no tenía cambios.");
        }
        Set<AsignacionTurno.Dia> dias = EnumSet.noneOf(AsignacionTurno.Dia.class);
        elegidos.forEach((d, ids) -> { if (!ids.isEmpty()) dias.add(d); });
        return ok("Horario de " + VentanillaApoyo.nombre(u) + " actualizado: " + EquipoApoyo.diasTexto(dias) + ". Rige desde hoy.");
    }

    // =============================================================== AYUDANTES
    /** Cierra hoy todas las asignaciones vigentes de una persona (ya no atiende ventanilla). */
    private void cerrarHorario(Long usuarioId) {
        LocalDate hoy = LocalDate.now();
        for (AsignacionTurno a : asignaciones.findByUsuarioId(usuarioId)) {
            if (EquipoApoyo.vigente(a, hoy)) {
                if (!a.getFechaInicio().isBefore(hoy)) {
                    asignaciones.delete(a);
                } else {
                    a.setFechaFin(hoy.minusDays(1));
                }
            }
        }
    }

    private Map<Long, List<AsignacionTurno>> vigentesPorUsuario() {
        LocalDate hoy = LocalDate.now();
        return asignaciones.todasConTurno().stream()
                .filter(a -> EquipoApoyo.vigente(a, hoy))
                .collect(Collectors.groupingBy(a -> a.getUsuario().getId()));
    }

    private boolean esYo(Usuario u) {
        return usuarioActual.principal().map(p -> p.getId().equals(u.getId())).orElse(false);
    }

    private static Set<Rol.Nombre> nombresRol(Usuario u) {
        Set<Rol.Nombre> s = EnumSet.noneOf(Rol.Nombre.class);
        u.getRoles().forEach(r -> s.add(r.getNombre()));
        return s;
    }

    private static Set<Rol.Nombre> rolesElegidos(List<String> valores) {
        Set<Rol.Nombre> s = new LinkedHashSet<>();
        if (valores != null) {
            for (String v : valores) {
                if ("RECEPCIONISTA".equals(v)) s.add(Rol.Nombre.RECEPCIONISTA);
                if ("ADMIN".equals(v)) s.add(Rol.Nombre.ADMIN);
            }
        }
        return s;
    }

    private static String rolesTexto(Set<Rol.Nombre> r) {
        List<String> t = new ArrayList<>();
        if (r.contains(Rol.Nombre.RECEPCIONISTA)) t.add("Recepcionista");
        if (r.contains(Rol.Nombre.ADMIN)) t.add("Administrador");
        return String.join(" y ", t);
    }

    private Rol rol(Rol.Nombre nombre) {
        return roles.findByNombre(nombre)
                .orElseThrow(() -> new IllegalStateException("Falta el rol " + nombre + " en la tabla rol"));
    }

    private static String limpio(String s) {
        return s == null ? "" : s.trim();
    }

    private static Resultado ok(String m) {
        return new Resultado(true, m);
    }

    private static Resultado err(String m) {
        return new Resultado(false, m);
    }
}
