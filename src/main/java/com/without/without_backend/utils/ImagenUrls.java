package com.without.without_backend.utils;

/** Ruta pública de una imagen guardada (la sirve ImagenRestController). */
public final class ImagenUrls {

    public static final String BASE = "/api/v1/imagenes/";

    private ImagenUrls() {
    }

    public static String de(String idImagen) {
        return idImagen == null ? null : BASE + idImagen;
    }
}
