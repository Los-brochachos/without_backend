package com.without.without_backend.services.notificacion;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.without.without_backend.utils.RolesEnum;

/**
 * Evento que publican los servicios. Destinatarios: usuarios concretos y/o todos los activos de un rol.
 * Se arma dentro de la transacción (textos ya resueltos) y se guarda después del commit.
 */
public record EventoNotificacion(String tipo, String titulo, String mensaje, String ruta, Set<Integer> usuarios, Set<RolesEnum> roles) {

    public static EventoNotificacion paraUsuarios(String tipo, String titulo, String mensaje, String ruta, Integer... usuarios) {
        return new EventoNotificacion(tipo, titulo, mensaje, ruta,
            Arrays.stream(usuarios).filter(Objects::nonNull).collect(Collectors.toSet()), Set.of());
    }

    /** Lo que recibe el ADMIN también lo recibe el SUPERADMIN. */
    public static EventoNotificacion paraRoles(String tipo, String titulo, String mensaje, String ruta, RolesEnum... roles) {
        Set<RolesEnum> destino = new HashSet<>(Arrays.asList(roles));
        if (destino.contains(RolesEnum.ADMIN)) destino.add(RolesEnum.SUPERADMIN);
        return new EventoNotificacion(tipo, titulo, mensaje, ruta, Set.of(), destino);
    }
}
