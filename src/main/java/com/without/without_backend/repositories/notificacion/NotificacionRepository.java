package com.without.without_backend.repositories.notificacion;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.without.without_backend.entities.notificacion.Notificacion;

/** Todas las consultas se limitan al correo del usuario autenticado. */
public interface NotificacionRepository extends JpaRepository<Notificacion, Integer> {

    List<Notificacion> findByUsuarioCorreoOrderByIdNotificacionDesc(String correo, Pageable limite);

    long countByUsuarioCorreoAndLeidaFalse(String correo);

    Optional<Notificacion> findByIdNotificacionAndUsuarioCorreo(Integer id, String correo);

    @Modifying
    @Query("update Notificacion n set n.leida = true where n.leida = false and n.usuario.idUsuario = (select u.idUsuario from Usuario u where u.correo = :correo)")
    int marcarTodas(@Param("correo") String correo);

    @Modifying
    @Query("delete from Notificacion n where n.leida = true and n.usuario.idUsuario = (select u.idUsuario from Usuario u where u.correo = :correo)")
    int borrarLeidas(@Param("correo") String correo);

    @Modifying
    @Query("delete from Notificacion n where n.fecha < :fecha")
    int borrarAnteriores(@Param("fecha") LocalDateTime fecha);
}
