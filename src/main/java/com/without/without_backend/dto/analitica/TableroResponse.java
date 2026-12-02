package com.without.without_backend.dto.analitica;

import java.util.List;

import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Conteo;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Hallazgo;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Periodo;

/** Tablero común de Atenciones y Fallas: el backend define textos y formatos; el frontend solo los dibuja. */
public record TableroResponse(
    Periodo periodo,
    List<Kpi> indicadores,
    List<Serie> series,
    List<Conteo> porEstado,
    List<Ranking> rankings,
    /** [día 0 = lunes … 6 = domingo][hora 0 … 23]. */
    long[][] mapaCalor,
    List<Hallazgo> hallazgos
) {
    public enum Formato { NUMERO, PORCENTAJE, HORAS, MINUTOS, DIAS, SOLES }

    /** mejora: SUBE (más es mejor), BAJA (menos es mejor) o NEUTRO. anterior null = no comparable. */
    public record Kpi(String titulo, String icono, Formato formato, Double actual, Double anterior, String mejora, String ayuda) {}

    /** Serie temporal en su propio gráfico (nunca dos ejes). tipo: linea o barras. */
    public record Serie(String titulo, String descripcion, String tipo, Formato formato, List<Punto> puntos) {}

    public record Punto(String etiqueta, double valor) {}

    public record Ranking(String titulo, String descripcion, Formato formato, List<Fila> filas) {}

    public record Fila(String nombre, double valor, String detalle) {}
}
