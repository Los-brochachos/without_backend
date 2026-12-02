package com.without.without_backend.dto.analitica;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Tablero de analítica de pedidos (GET /api/v1/analitica/pedidos).
 * Todo se calcula sobre los pedidos REGISTRADOS en el periodo [desde, hasta]; los indicadores se comparan con el
 * periodo inmediatamente anterior de la misma duración.
 */
public record AnaliticaPedidosResponse(
    Periodo periodo,
    Indicadores indicadores,
    List<PuntoTendencia> tendencia,
    List<PuntoPronostico> pronostico,
    List<EtapaEmbudo> embudo,
    long cancelados,
    List<Conteo> porPrioridad,
    List<ProductoTop> topProductos,
    List<ClienteTop> topClientes,
    /** [día 0 = lunes … 6 = domingo][hora 0 … 23]: pedidos recibidos en cada franja. */
    long[][] mapaCalor,
    List<TiempoEtapa> tiemposEtapa,
    List<Hallazgo> hallazgos
) {

    /** granularidad: HORA (un solo día), DIA (hasta 45 días), SEMANA (hasta 180) o MES. */
    public record Periodo(LocalDate desde, LocalDate hasta, String granularidad, LocalDate desdeAnterior, LocalDate hastaAnterior) {}

    /** Valor actual y del periodo anterior (null si no aplica, p. ej. sin entregas para medir). */
    public record Indicador(Double actual, Double anterior) {}

    public record Indicadores(
        Indicador pedidos,
        Indicador ingresos,
        Indicador ticketPromedio,
        /** % de pedidos cancelados. */
        Indicador tasaCancelacion,
        /** % de pedidos entregados en o antes de la fecha estimada. */
        Indicador entregaATiempo,
        /** Días promedio desde que se recibe hasta que se entrega. */
        Indicador cicloDias
    ) {}

    public record PuntoTendencia(String etiqueta, LocalDate inicio, long pedidos, BigDecimal ingresos, long cancelados) {}

    /** Proyección por regresión lineal sobre la tendencia (con banda de ± 1 error estándar). */
    public record PuntoPronostico(String etiqueta, LocalDate inicio, double pedidos, double minimo, double maximo) {}

    /** Pedidos que alcanzaron cada etapa (RECIBIDO → EN_PREPARACION → DESPACHADO → ENTREGADO). */
    public record EtapaEmbudo(String estado, long pedidos) {}

    public record Conteo(String clave, long total) {}

    public record ProductoTop(String nombre, String unidadMedida, BigDecimal cantidad, BigDecimal ingresos) {}

    public record ClienteTop(String razonSocial, long pedidos, BigDecimal ingresos) {}

    /** Horas promedio entre dos estados consecutivos (detecta el cuello de botella). */
    public record TiempoEtapa(String desde, String hasta, double horasPromedio, double horasMediana, long muestras) {}

    /** Conclusión generada automáticamente. tipo: positivo, alerta o info. */
    public record Hallazgo(String tipo, String titulo, String detalle) {}
}
