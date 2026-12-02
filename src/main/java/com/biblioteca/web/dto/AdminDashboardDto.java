package com.biblioteca.web.dto;

import java.math.BigDecimal;

/** Objetos del Dashboard y de Reportes del Administrador. */
public final class AdminDashboardDto {

    private AdminDashboardDto() {
    }

    /** Tarjetas KPI de la vista general. */
    public record Kpis(int prestamosActivos, int prestamosVencidos, int reservasEnCola, int reservasPorRecoger,
                       BigDecimal multasPendientes, int multasCantidad, int cuentasBloqueadas, int bloqueosPermanentes) {
    }

    /** Un mes del gráfico de barras. alto* = porcentaje (0-100) de la altura de la barra. */
    public record PuntoMes(String mes, int prestamos, int devoluciones, int altoPrestamos, int altoDevoluciones) {
    }

    /** Dona "Estado del catálogo": disponibles / prestados / dañados (en mantenimiento). */
    public record EstadoCatalogo(int total, int disponibles, int prestados, int danados, int pctDisponible, int pctPrestado) {
        /** Donde termina el tramo de "prestados" en la dona. */
        public int corte() {
            return pctDisponible + pctPrestado;
        }
    }

    public record LibroSolicitado(int puesto, String titulo, String autor, int prestamos, int tono, String imagen) {
    }

    /** Préstamos por sección (ubicacion.seccion): porcentaje del total. */
    public record Seccion(String nombre, int porcentaje) {
    }

    public record ResumenReportes(int prestamosMes, String variacionPrestamos, int lectoresNuevos, String variacionLectores,
                                  int devoluciones, String puntualidad, int reservasActivas) {
    }

    /** Desempeño por turno (tablas turno y asignacion_turno). */
    public record Turno(String nombre, String horario, int recepcionistas, int prestamos, int devoluciones,
                        int multasCobradas, BigDecimal montoCobrado, int ejemplares) {
    }

    /** Desempeño por recepcionista (prestamo.entregado_por / recibido_por, multa.cobrado_por, ejemplar.registrado_por). */
    public record Recepcionista(String nombre, String turno, String dias, int prestamos, int devoluciones,
                                int multasCobradas, BigDecimal montoCobrado, int ejemplares) {
    }
}