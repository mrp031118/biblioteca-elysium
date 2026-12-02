package com.biblioteca.web.dto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Objetos de las pantallas Gestión de personal, Gestión de turnos y Supervisión de cuentas del Administrador. */
public final class AdminEquipoDto {

    private AdminEquipoDto() {
    }

    // ============================================================== PERSONAL
    /** Una persona del equipo (recepcionista o administrador). yo = es quien inició sesión. */
    public record Persona(Long id, String nombre, String nombres, String apellidos, String iniciales, String dni,
                          String correo, String telefono, boolean admin, boolean recepcionista, boolean lector,
                          String estado, String turno, String dias, String registro, boolean yo) {

        /** "RECEPCIONISTA,ADMIN": para marcar las casillas de roles al abrir "Editar". */
        public String rolesCsv() {
            List<String> r = new ArrayList<>();
            if (recepcionista) r.add("RECEPCIONISTA");
            if (admin) r.add("ADMIN");
            return String.join(",", r);
        }

        public boolean activo() {
            return !"INACTIVO".equals(estado);
        }
    }

    public record ResumenPersonal(int total, int recepcionistas, int administradores, int inactivos) {
    }

    /** Formulario de alta / edición de personal (id == null → crear). */
    public static class PersonaForm {
        private Long id;
        private String nombres;
        private String apellidos;
        private String dni;
        private String correo;
        private String telefono;
        private String contrasena;           // al crear: obligatoria; al editar: solo si se quiere cambiar
        private List<String> roles;          // RECEPCIONISTA y/o ADMIN

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getNombres() { return nombres; }
        public void setNombres(String nombres) { this.nombres = nombres; }
        public String getApellidos() { return apellidos; }
        public void setApellidos(String apellidos) { this.apellidos = apellidos; }
        public String getDni() { return dni; }
        public void setDni(String dni) { this.dni = dni; }
        public String getCorreo() { return correo; }
        public void setCorreo(String correo) { this.correo = correo; }
        public String getTelefono() { return telefono; }
        public void setTelefono(String telefono) { this.telefono = telefono; }
        public String getContrasena() { return contrasena; }
        public void setContrasena(String contrasena) { this.contrasena = contrasena; }
        public List<String> getRoles() { return roles; }
        public void setRoles(List<String> roles) { this.roles = roles; }
    }

    // =============================================================== TURNOS
    /** Un turno (tabla turno). usado = tiene asignaciones (entonces no se puede eliminar). */
    public record TurnoFila(Long id, String nombre, String nombreBase, String inicio, String fin, String horario,
                            int personas, boolean usado) {
    }

    /** Un día de la semana en el formulario de horario: clave = nombre de las casillas ("lunes"), nombre = "Lunes". */
    public record DiaFila(String clave, String nombre) {
    }

    /** Un día del horario semanal de una recepcionista: qué turnos tiene ese día. */
    public record Celda(String dia, String corto, List<String> turnos) {
    }

    /**
     * Horario semanal de una recepcionista.
     * porDia: "LUNES" → "1,2" (ids de turno), para marcar las casillas al abrir "Editar horario".
     */
    public record Horario(Long usuarioId, String nombre, String iniciales, String estado, String resumen,
                          List<Celda> celdas, Map<String, String> porDia) {

        public String csv(String dia) {
            return porDia.getOrDefault(dia, "");
        }
    }

    // =============================================================== CUENTAS
    /** Un lector visto por el administrador. */
    public record Cuenta(Long id, String nombre, String iniciales, String numero, String dni, String correo,
                         String telefono, String estado, int vecesBloqueado, int prestamosAbiertos, int conRetraso,
                         int maxDiasRetraso, BigDecimal deuda, String registro, boolean personal) {

        public boolean bloqueada() {
            return "BLOQUEADO".equals(estado) || "BLOQUEADO_PERMANENTE".equals(estado);
        }

        public boolean debe() {
            return deuda.signum() > 0;
        }
    }

    public record ResumenCuentas(int lectores, int activos, int bloqueados, int permanentes, int inactivos) {
    }
}
