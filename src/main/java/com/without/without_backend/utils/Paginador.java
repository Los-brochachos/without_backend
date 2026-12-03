package com.without.without_backend.utils;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import com.without.without_backend.repositories.ListadoPaginable;

import com.without.without_backend.dto.comun.PaginaResponse;

/** Paginación común (GET .../paginado): la base de datos filtra, ordena, cuenta y devuelve solo la página pedida. */
public final class Paginador {

    public static final int TAMANIO_MAXIMO = 50;

    private Paginador() {
    }

    /** Aplica todos los filtros (Y). pagina empieza en 0; tamanio de 1 a 50 (si no, 400). */
    public static <E, D> PaginaResponse<D> paginar(ListadoPaginable<E> repositorio, int pagina, int tamanio, Sort orden,
            Function<E, D> aDto, List<Specification<E>> filtros) {
        if (pagina < 0) throw new IllegalArgumentException("El número de página no puede ser negativo");
        if (tamanio < 1 || tamanio > TAMANIO_MAXIMO) {
            throw new IllegalArgumentException("El tamaño de página debe estar entre 1 y " + TAMANIO_MAXIMO);
        }
        return PaginaResponse.de(repositorio.findAll(Specification.allOf(filtros), PageRequest.of(pagina, tamanio, orden)).map(aDto));
    }
}
