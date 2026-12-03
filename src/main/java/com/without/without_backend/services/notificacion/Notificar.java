package com.without.without_backend.services.notificacion;

import static com.without.without_backend.services.notificacion.EventoNotificacion.paraRoles;
import static com.without.without_backend.services.notificacion.EventoNotificacion.paraUsuarios;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.without.without_backend.entities.atencion.Alerta;
import com.without.without_backend.entities.atencion.Atencion;
import com.without.without_backend.entities.cisterna.Falla;
import com.without.without_backend.entities.pedido.Pedido;
import com.without.without_backend.entities.trabajador.Conductor;
import com.without.without_backend.utils.RolesEnum;
import com.without.without_backend.utils.pedido.EstadoPedido;

/** Qué se notifica, a quién y con qué texto (todo en un solo lugar). */
public final class Notificar {

    private static final DateTimeFormatter CUANDO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private Notificar() {
    }

    // ---------- Pedidos ----------
    public static EventoNotificacion pedidoNuevo(Pedido p) {
        return paraRoles("PEDIDO", "Nuevo pedido #" + p.getIdPedido(), cliente(p) + " registró un pedido que falta programar.",
            "/dashboard/pedidos", RolesEnum.PROGRAMADOR, RolesEnum.ADMIN);
    }

    public static EventoNotificacion pedidoCambioEstado(Pedido p, EstadoPedido estado) {
        String texto = switch (estado) {
            case EN_PREPARACION -> "Tu pedido está en preparación.";
            case DESPACHADO -> "Tu pedido va en camino.";
            case ENTREGADO -> "Tu pedido fue entregado.";
            case CANCELADO -> "Tu pedido fue cancelado.";
            case RECIBIDO -> "Tu pedido volvió a la espera de programación.";
        };
        return paraUsuarios("PEDIDO", "Pedido #" + p.getIdPedido(), texto, "/cliente/pedidos/" + p.getIdPedido(), usuario(p));
    }

    public static EventoNotificacion pedidoCanceladoPorCliente(Pedido p) {
        return paraRoles("PEDIDO", "Pedido #" + p.getIdPedido() + " cancelado", cliente(p) + " canceló su pedido.",
            "/dashboard/pedidos", RolesEnum.PROGRAMADOR, RolesEnum.ADMIN, RolesEnum.ANALISTA);
    }

    // ---------- Atenciones ----------
    public static EventoNotificacion atencionAsignada(Atencion a) {
        return paraUsuarios("ATENCION", "Nueva atención #" + a.getIdAtencion(), "Te asignaron una atención para el " + cuando(a.getFechaInicioProgramada()) + ".",
            "/dashboard/atenciones", usuario(a.getConductor()));
    }

    public static EventoNotificacion atencionReprogramada(Atencion a) {
        return paraUsuarios("ATENCION", "Atención #" + a.getIdAtencion() + " actualizada", "Revisa tu atención del " + cuando(a.getFechaInicioProgramada()) + ".",
            "/dashboard/atenciones", usuario(a.getConductor()));
    }

    public static EventoNotificacion atencionRetirada(Atencion a, Conductor anterior) {
        return paraUsuarios("ATENCION", "Atención #" + a.getIdAtencion() + " reasignada", "Esta atención ya no está a tu cargo.", "/dashboard/atenciones", usuario(anterior));
    }

    public static EventoNotificacion atencionCancelada(Atencion a) {
        return paraUsuarios("ATENCION", "Atención #" + a.getIdAtencion() + " cancelada", "Se canceló tu atención del " + cuando(a.getFechaInicioProgramada()) + ".",
            "/dashboard/atenciones", usuario(a.getConductor()));
    }

    public static EventoNotificacion atencionFinalizada(Atencion a) {
        return paraRoles("ATENCION", "Atención #" + a.getIdAtencion() + " finalizada", "El conductor confirmó la entrega.", "/dashboard/atenciones", RolesEnum.PROGRAMADOR);
    }

    /** Al cliente: cuándo será su entrega (al programar o reprogramar). */
    public static EventoNotificacion entregaProgramada(Atencion a, boolean cambio) {
        Pedido p = a.getPedido();
        Integer id = p == null ? null : p.getIdPedido();
        return paraUsuarios("PEDIDO", "Pedido #" + id, (cambio ? "Tu entrega cambió al " : "Tu entrega se programó para el ") + cuando(a.getFechaInicioProgramada()) + ".",
            "/cliente/pedidos/" + id, usuario(p));
    }

    // ---------- Alertas ----------
    public static EventoNotificacion alertaNueva(Alerta a) {
        return paraRoles("ALERTA", "Nueva alerta #" + a.getIdAlerta(), a.getMensaje() == null ? "Un conductor reportó una incidencia." : a.getMensaje(),
            "/dashboard/alertas", RolesEnum.PROGRAMADOR, RolesEnum.ADMIN);
    }

    public static EventoNotificacion alertaActualizada(Alerta a, boolean atendida) {
        Conductor c = a.getAtencion() == null ? null : a.getAtencion().getConductor();
        return paraUsuarios("ALERTA", "Alerta #" + a.getIdAlerta() + (atendida ? " atendida" : " revisada"),
            atendida ? "Tu incidencia fue atendida." : "El programador ya revisó tu incidencia.", "/dashboard/alertas", usuario(c));
    }

    // ---------- Fallas ----------
    public static EventoNotificacion fallaNueva(Falla f) {
        return paraRoles("FALLA", "Nueva falla #" + f.getIdFalla(), cisterna(f) + ": " + f.getDescripcion(), "/dashboard/fallas",
            RolesEnum.ADMIN, RolesEnum.TECNICO);
    }

    public static EventoNotificacion fallaResuelta(Falla f) {
        return paraRoles("FALLA", "Falla #" + f.getIdFalla() + " resuelta", cisterna(f) + " quedó reparada.", "/dashboard/fallas", RolesEnum.ADMIN);
    }

    // ---------- Datos opcionales ----------
    private static Integer usuario(Pedido p) {
        return p == null || p.getCliente() == null || p.getCliente().getUsuario() == null ? null : p.getCliente().getUsuario().getIdUsuario();
    }

    private static Integer usuario(Conductor c) {
        return c == null || c.getTrabajador() == null || c.getTrabajador().getUsuario() == null ? null : c.getTrabajador().getUsuario().getIdUsuario();
    }

    private static String cliente(Pedido p) {
        return p.getCliente() == null || p.getCliente().getRazonSocial() == null ? "Un cliente" : p.getCliente().getRazonSocial();
    }

    private static String cisterna(Falla f) {
        return f.getCisterna() == null || f.getCisterna().getNombre() == null ? "Una cisterna" : f.getCisterna().getNombre();
    }

    private static String cuando(LocalDateTime fecha) {
        return fecha == null ? "día programado" : fecha.format(CUANDO);
    }
}
