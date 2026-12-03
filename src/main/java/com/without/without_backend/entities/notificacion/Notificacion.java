package com.without.without_backend.entities.notificacion;

import java.time.LocalDateTime;

import com.without.without_backend.entities.usuario.Usuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Aviso personal de un evento del negocio (un registro por destinatario). */
@Entity
@Table(name = "notificacion", indexes = @Index(name = "idx_notificacion_usuario_leida", columnList = "id_usuario, leida"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer idNotificacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "id_usuario", nullable = false)
    private Usuario usuario;

    /** PEDIDO, ATENCION, ALERTA o FALLA (define el ícono). */
    @Column(nullable = false, length = 20)
    private String tipo;

    @Column(nullable = false, length = 120)
    private String titulo;

    @Column(nullable = false, length = 300)
    private String mensaje;

    /** Pantalla del portal que se abre al pulsarla. */
    @Column(nullable = false, length = 150)
    private String ruta;

    @Column(nullable = false)
    private boolean leida;

    @Column(nullable = false)
    private LocalDateTime fecha;
}
