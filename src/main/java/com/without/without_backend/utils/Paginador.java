package com.without.without_backend.utils;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.without.without_backend.dto.comun.PaginaResponse;

/**
 * Paginación común de los listados (GET .../paginado).
 * - Valida página y tamaño con las mismas reglas que Pedidos (página >= 0, tamaño 1..50; si no, 400).
 * - Aplica la búsqueda de texto (q) y el filtro de estado ANTES de recortar la página,
 *   así totalElementos y totalPaginas corresponden al resultado filtrado.
 * - Responde siempre con {@link PaginaResponse}, el mismo formato que /pedidos/paginado.
 *
 * Se usa sobre los listados que ya calcula cada servicio (con sus reglas: perfiles ocultos del
 * SUPERADMIN, orden, mapeo a DTO), por eso los resultados coinciden con los endpoints sin paginar.
 */
public final class Paginador {

    public static final int TAMANIO_MAXIMO = 50;

    private Paginador() {
    }

    /** Filtra y devuelve solo la página pedida (pagina empieza en 0). */
    public static <T> PaginaResponse<T> paginar(List<T> datos, int pagina, int tamanio, Predicate<T> filtro) {
        validar(pagina, tamanio);
        List<T> filtrados = datos.stream().filter(filtro).toList();
        int desde = (int) Math.min((long) pagina * tamanio, filtrados.size());
        int hasta = Math.min(desde + tamanio, filtrados.size());
        return PaginaResponse.de(new PageImpl<>(filtrados.subList(desde, hasta), PageRequest.of(pagina, tamanio), filtrados.size()));
    }

    public static void validar(int pagina, int tamanio) {
        if (pagina < 0) {
            throw new IllegalArgumentException("El número de página no puede ser negativo");
        }
        if (tamanio < 1 || tamanio > TAMANIO_MAXIMO) {
            throw new IllegalArgumentException("El tamaño de página debe estar entre 1 y " + TAMANIO_MAXIMO);
        }
    }

    /**
     * true si no hay texto de búsqueda o si alguno de los valores lo contiene.
     * No distingue mayúsculas ni tildes ("garcia" encuentra "García").
     */
    public static boolean coincide(String q, Object... valores) {
        if (q == null || q.isBlank()) return true;
        String buscado = normalizar(q);
        for (Object valor : valores) {
            if (valor != null && normalizar(String.valueOf(valor)).contains(buscado)) return true;
        }
        return false;
    }

    /** true si no se filtra por estado (vacío o "TODOS") o si el valor coincide. */
    public static boolean mismoValor(String filtro, Object valor) {
        if (filtro == null || filtro.isBlank() || filtro.equalsIgnoreCase("TODOS")) return true;
        return valor != null && String.valueOf(valor).equalsIgnoreCase(filtro.trim());
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
            .replaceAll("\\p{M}", "")
            .toLowerCase(Locale.ROOT)
            .trim();
    }
}
