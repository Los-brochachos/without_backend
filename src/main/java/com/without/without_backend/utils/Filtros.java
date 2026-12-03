package com.without.without_backend.utils;

import java.text.Normalizer;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.From;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Filtros de los listados paginados. Se traducen a WHERE, así la base de datos filtra, cuenta y recorta (LIMIT/OFFSET).
 * Los campos son rutas ("usuario.correo"); "nombres+apellidos" busca en los dos unidos por un espacio.
 */
public final class Filtros {

    private static final String[][] TILDES = { { "á", "a" }, { "é", "e" }, { "í", "i" }, { "ó", "o" }, { "ú", "u" }, { "ü", "u" }, { "ñ", "n" } };

    private Filtros() {
    }

    /** Contiene q en alguno de los campos, sin distinguir mayúsculas ni tildes (igual en MySQL y en TiDB). Vacío = sin filtro. */
    public static <T> Specification<T> texto(String q, String... campos) {
        return (root, query, cb) -> {
            if (q == null || q.isBlank()) return cb.conjunction();
            String patron = "%" + normalizar(q).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            Predicate[] opciones = new Predicate[campos.length];
            for (int i = 0; i < campos.length; i++) opciones[i] = cb.like(sinTildes(cb, columna(root, cb, campos[i])), patron, '\\');
            return cb.or(opciones);
        };
    }

    /** Igual al valor (texto o enum). Vacío o TODOS = sin filtro; un valor inexistente no devuelve nada. */
    public static <T> Specification<T> igual(String campo, String valor) {
        return (root, query, cb) -> valor == null || valor.isBlank() || valor.equalsIgnoreCase("TODOS")
            ? cb.conjunction()
            : cb.equal(comoTexto(ruta(root, campo)), valor.trim().toUpperCase(Locale.ROOT));
    }

    /** Oculta los perfiles del SUPERADMIN (ver PerfilSuperadmin). */
    public static <T> Specification<T> sinSuperadmin(String campoRol) {
        return (root, query, cb) -> cb.notEqual(ruta(root, campoRol), RolesEnum.SUPERADMIN);
    }

    private static Expression<String> columna(Root<?> root, CriteriaBuilder cb, String campo) {
        String[] partes = campo.split("\\+");
        Expression<String> e = comoTexto(ruta(root, partes[0]));
        for (int i = 1; i < partes.length; i++) e = cb.concat(cb.concat(e, " "), comoTexto(ruta(root, partes[i])));
        return e;
    }

    @SuppressWarnings("unchecked")
    private static Expression<String> comoTexto(Path<?> ruta) {
        return ruta.getJavaType() == String.class ? (Path<String>) ruta : ruta.as(String.class);
    }

    private static Expression<String> sinTildes(CriteriaBuilder cb, Expression<String> e) {
        Expression<String> r = cb.lower(e);
        for (String[] t : TILDES) r = cb.function("replace", String.class, r, cb.literal(t[0]), cb.literal(t[1]));
        return r;
    }

    /** LEFT JOIN reutilizado: una relación vacía no elimina la fila. */
    private static Path<?> ruta(From<?, ?> raiz, String campo) {
        String[] partes = campo.split("\\.");
        From<?, ?> actual = raiz;
        for (int i = 0; i < partes.length - 1; i++) {
            String parte = partes[i];
            From<?, ?> origen = actual;
            actual = origen.getJoins().stream().filter(j -> j.getAttribute().getName().equals(parte)).findFirst()
                .<From<?, ?>>map(j -> (Join<?, ?>) j).orElseGet(() -> origen.join(parte, JoinType.LEFT));
        }
        return actual.get(partes[partes.length - 1]);
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}
