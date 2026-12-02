package com.without.without_backend.entities.imagen;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Imagen ya convertida a WebP (fotos de productos y de perfil).
 * Se guarda en la base de datos y no en disco: el disco de Render es efímero (se borra en cada despliegue),
 * mientras que la base (TiDB/MySQL) persiste y se respalda junto con el resto de los datos.
 * El id es un UUID aleatorio: la URL pública (/api/v1/imagenes/{id}) no se puede adivinar ni recorrer.
 */
@Entity
@Table(name = "imagen")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Imagen {

    @Id
    @Column(length = 36)
    private String idImagen;

    /** Bytes WebP. Con length 5 MB Hibernate crea MEDIUMBLOB en MySQL/TiDB. */
    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, length = 5_000_000)
    private byte[] contenido;

    @Column(nullable = false, length = 30)
    private String tipoContenido;

    @Column(nullable = false)
    private Integer ancho;

    @Column(nullable = false)
    private Integer alto;

    /** Tamaño del archivo original subido (para mostrar el ahorro de la conversión). */
    @Column(nullable = false)
    private Long bytesOriginal;

    @Column(nullable = false)
    private Long bytesWebp;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime fechaCreacion;
}
