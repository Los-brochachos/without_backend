package com.without.without_backend.services.analitica;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.ClienteTop;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Conteo;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.EtapaEmbudo;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Hallazgo;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Indicador;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Indicadores;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Periodo;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.ProductoTop;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.PuntoPronostico;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.PuntoTendencia;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.TiempoEtapa;
import com.without.without_backend.entities.pedido.DetallePedido;
import com.without.without_backend.entities.pedido.Pedido;
import com.without.without_backend.entities.pedido.SeguimientoPedido;
import com.without.without_backend.repositories.pedido.PedidoRepository;
import com.without.without_backend.repositories.pedido.SeguimientoPedidoRepository;
import com.without.without_backend.utils.Estado;
import com.without.without_backend.utils.pedido.EstadoPedido;
import com.without.without_backend.utils.pedido.PrioridadPedido;

import lombok.RequiredArgsConstructor;

/**
 * Analítica de pedidos para ANALISTA y ADMIN (solo lectura).
 * Carga en dos consultas los pedidos del periodo y del periodo anterior (con detalles y productos) y su historial de
 * estados, y calcula en memoria: indicadores con variación, tendencia, pronóstico, embudo, rankings, mapa de calor,
 * tiempos por etapa y hallazgos en lenguaje natural.
 */
@Service
@RequiredArgsConstructor
public class AnaliticaService {

    static final ZoneId LIMA = ZoneId.of("America/Lima");
    static final int DIAS_POR_DEFECTO = 90;
    static final long MAX_DIAS = 3 * 366;
    static final Locale ES = Locale.of("es", "PE");
    private static final List<EstadoPedido> FLUJO =
        List.of(EstadoPedido.RECIBIDO, EstadoPedido.EN_PREPARACION, EstadoPedido.DESPACHADO, EstadoPedido.ENTREGADO);
    private static final int TOP = 8;

    private final PedidoRepository pedidoRepository;
    private final SeguimientoPedidoRepository seguimientoRepository;

    enum Granularidad { HORA, DIA, SEMANA, MES }

    @Transactional(readOnly = true)
    public AnaliticaPedidosResponse pedidos(LocalDate desdeParam, LocalDate hastaParam) {
        LocalDate hasta = hastaParam != null ? hastaParam : LocalDate.now(LIMA);
        LocalDate desde = desdeParam != null ? desdeParam : hasta.minusDays(DIAS_POR_DEFECTO - 1L);
        if (desde.isAfter(hasta)) throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final.");
        long dias = ChronoUnit.DAYS.between(desde, hasta) + 1;
        if (dias > MAX_DIAS) throw new IllegalArgumentException("El periodo máximo es de 3 años.");
        LocalDate desdeAnterior = desde.minusDays(dias);
        LocalDate hastaAnterior = desde.minusDays(1);

        List<Pedido> todos = pedidoRepository.findByFechaRegistroBetween(desdeAnterior, hasta);
        Map<Integer, Map<EstadoPedido, LocalDateTime>> historial = new LinkedHashMap<>();
        for (SeguimientoPedido s : seguimientoRepository.findByPedidoFechaRegistroBetweenOrderByFechaHoraAsc(desdeAnterior, hasta)) {
            // Orden ascendente + putIfAbsent: queda la PRIMERA vez que el pedido llegó a cada estado.
            historial.computeIfAbsent(s.getPedido().getIdPedido(), k -> new EnumMap<>(EstadoPedido.class))
                .putIfAbsent(s.getEstado(), s.getFechaHora());
        }
        List<Pedido> actual = todos.stream().filter(p -> !p.getFechaRegistro().isBefore(desde)).toList();
        List<Pedido> anterior = todos.stream().filter(p -> p.getFechaRegistro().isBefore(desde)).toList();

        // Un solo día se analiza por hora; luego día, semana o mes según la duración.
        Granularidad granularidad = granularidadDe(dias);
        // Un periodo en curso (esta semana, este mes, este año) no dibuja el futuro como "0 pedidos":
        // la tendencia llega hasta hoy y el resto del periodo lo cubre la proyección.
        LocalDateTime ahora = LocalDateTime.now(LIMA);
        LocalDate hastaReal = hasta.isAfter(ahora.toLocalDate()) ? ahora.toLocalDate() : hasta;
        List<PuntoTendencia> tendencia = granularidad == Granularidad.HORA
            ? tendenciaPorHora(actual, historial, desde, ahora)
            : tendencia(actual, desde, hastaReal, granularidad);
        List<PuntoPronostico> pronostico = granularidad == Granularidad.HORA || desde.isAfter(hastaReal)
            ? List.of() : pronostico(tendencia, granularidad, hasta);
        long[][] mapa = mapaCalor(actual, historial);
        List<TiempoEtapa> tiempos = tiemposEtapa(actual, historial);
        List<ProductoTop> productos = topProductos(actual);
        List<ClienteTop> clientes = topClientes(actual);
        Indicadores indicadores = new Indicadores(
            indicador(actual, anterior, l -> (double) l.size()),
            indicador(actual, anterior, l -> ingresos(l).doubleValue()),
            indicador(actual, anterior, AnaliticaService::ticketPromedio),
            indicador(actual, anterior, AnaliticaService::tasaCancelacion),
            indicador(actual, anterior, l -> entregaATiempo(l, historial)),
            indicador(actual, anterior, l -> cicloDias(l, historial)));

        return new AnaliticaPedidosResponse(
            new Periodo(desde, hasta, granularidad.name(), desdeAnterior, hastaAnterior),
            indicadores, tendencia, pronostico, embudo(actual, historial),
            actual.stream().filter(p -> p.getEstado() == EstadoPedido.CANCELADO).count(),
            porPrioridad(actual), productos, clientes, mapa, tiempos,
            hallazgos(indicadores, tiempos, mapa, productos, clientes, pronostico, granularidad, actual.size()));
    }

    // ===================== Indicadores =====================

    private interface Medida { Double de(List<Pedido> pedidos); }

    private static Indicador indicador(List<Pedido> actual, List<Pedido> anterior, Medida medida) {
        return new Indicador(redondear(medida.de(actual)), anterior.isEmpty() ? null : redondear(medida.de(anterior)));
    }

    /** Importe del pedido: detalles activos (cantidad × precio pactado). Un pedido cancelado no genera ingreso. */
    static BigDecimal ingreso(Pedido p) {
        if (p.getEstado() == EstadoPedido.CANCELADO || p.getDetalles() == null) return BigDecimal.ZERO;
        return p.getDetalles().stream().filter(d -> d.getEstado() == Estado.ACTIVO)
            .map(AnaliticaService::importe).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal importe(DetallePedido d) {
        return d.getCantidad() == null || d.getPrecioUnitario() == null ? BigDecimal.ZERO : d.getCantidad().multiply(d.getPrecioUnitario());
    }

    private static BigDecimal ingresos(List<Pedido> pedidos) {
        return pedidos.stream().map(AnaliticaService::ingreso).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Double ticketPromedio(List<Pedido> pedidos) {
        long validos = pedidos.stream().filter(p -> p.getEstado() != EstadoPedido.CANCELADO).count();
        return validos == 0 ? null : ingresos(pedidos).doubleValue() / validos;
    }

    private static Double tasaCancelacion(List<Pedido> pedidos) {
        if (pedidos.isEmpty()) return null;
        return 100.0 * pedidos.stream().filter(p -> p.getEstado() == EstadoPedido.CANCELADO).count() / pedidos.size();
    }

    private static Double entregaATiempo(List<Pedido> pedidos, Map<Integer, Map<EstadoPedido, LocalDateTime>> historial) {
        long medidos = 0;
        long aTiempo = 0;
        for (Pedido p : pedidos) {
            LocalDateTime entrega = momento(historial, p, EstadoPedido.ENTREGADO);
            if (p.getEstado() != EstadoPedido.ENTREGADO || entrega == null || p.getFechaEntregaEstimada() == null) continue;
            medidos++;
            if (!entrega.toLocalDate().isAfter(p.getFechaEntregaEstimada())) aTiempo++;
        }
        return medidos == 0 ? null : 100.0 * aTiempo / medidos;
    }

    private static Double cicloDias(List<Pedido> pedidos, Map<Integer, Map<EstadoPedido, LocalDateTime>> historial) {
        return pedidos.stream()
            .map(p -> horasEntre(momento(historial, p, EstadoPedido.RECIBIDO), momento(historial, p, EstadoPedido.ENTREGADO)))
            .filter(h -> h != null).mapToDouble(h -> h / 24.0).average().stream().boxed().findFirst().orElse(null);
    }

    // ===================== Tendencia y pronóstico =====================

    static Granularidad granularidadDe(long dias) {
        return dias == 1 ? Granularidad.HORA
            : dias <= 45 ? Granularidad.DIA : dias <= 180 ? Granularidad.SEMANA : Granularidad.MES;
    }

    static LocalDate inicioDe(LocalDate fecha, Granularidad g) {
        return switch (g) {
            case HORA, DIA -> fecha;
            case SEMANA -> fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MES -> fecha.withDayOfMonth(1);
        };
    }

    static LocalDate siguiente(LocalDate inicio, Granularidad g) {
        return switch (g) {
            case HORA, DIA -> inicio.plusDays(1);
            case SEMANA -> inicio.plusWeeks(1);
            case MES -> inicio.plusMonths(1);
        };
    }

    static String etiqueta(LocalDate inicio, Granularidad g) {
        return switch (g) {
            case HORA, DIA -> inicio.format(DateTimeFormatter.ofPattern("dd/MM"));
            case SEMANA -> "Sem. " + inicio.format(DateTimeFormatter.ofPattern("dd/MM"));
            case MES -> inicio.getMonth().getDisplayName(TextStyle.SHORT, ES).replace(".", "") + " " + inicio.getYear();
        };
    }

    private static List<PuntoTendencia> tendencia(List<Pedido> pedidos, LocalDate desde, LocalDate hasta, Granularidad g) {
        Map<LocalDate, List<Pedido>> porGrupo = pedidos.stream()
            .collect(Collectors.groupingBy(p -> inicioDe(p.getFechaRegistro(), g)));
        List<PuntoTendencia> puntos = new ArrayList<>();
        // Se recorren TODOS los grupos del periodo: los vacíos van con 0 para no deformar la línea.
        for (LocalDate inicio = inicioDe(desde, g); !inicio.isAfter(hasta); inicio = siguiente(inicio, g)) {
            List<Pedido> grupo = porGrupo.getOrDefault(inicio, List.of());
            puntos.add(new PuntoTendencia(etiqueta(inicio, g), inicio, grupo.size(),
                ingresos(grupo).setScale(2, RoundingMode.HALF_UP),
                grupo.stream().filter(p -> p.getEstado() == EstadoPedido.CANCELADO).count()));
        }
        return puntos;
    }

    /**
     * Un día por horas (00:00 … 23:00), según la hora en que se RECIBIÓ cada pedido (su seguimiento).
     * Si el día es hoy, llega solo hasta la hora actual. El campo "inicio" es el mismo día en todos los puntos.
     */
    private static List<PuntoTendencia> tendenciaPorHora(List<Pedido> pedidos, Map<Integer, Map<EstadoPedido, LocalDateTime>> historial,
            LocalDate dia, LocalDateTime ahora) {
        Map<Integer, List<Pedido>> porHora = pedidos.stream().collect(Collectors.groupingBy(p -> {
            LocalDateTime recibido = momento(historial, p, EstadoPedido.RECIBIDO);
            return recibido == null ? 0 : recibido.getHour();
        }));
        int ultimaHora = dia.equals(ahora.toLocalDate()) ? ahora.getHour() : dia.isAfter(ahora.toLocalDate()) ? -1 : 23;
        List<PuntoTendencia> puntos = new ArrayList<>();
        for (int h = 0; h <= ultimaHora; h++) {
            List<Pedido> grupo = porHora.getOrDefault(h, List.of());
            puntos.add(new PuntoTendencia(String.format("%02d:00", h), dia, grupo.size(),
                ingresos(grupo).setScale(2, RoundingMode.HALF_UP),
                grupo.stream().filter(p -> p.getEstado() == EstadoPedido.CANCELADO).count()));
        }
        return puntos;
    }

    /**
     * Regresión lineal por mínimos cuadrados sobre la cantidad de pedidos; banda = ± 1 error estándar del ajuste.
     * Si el periodo sigue en curso (hasta es futuro) se proyecta hasta su final; si ya terminó, 7 días / 4 semanas / 3 meses.
     */
    static List<PuntoPronostico> pronostico(List<PuntoTendencia> tendencia, Granularidad g, LocalDate hastaPeriodo) {
        int n = tendencia.size();
        if (n < 4) return List.of();
        double sx = 0, sy = 0, sxy = 0, sxx = 0;
        for (int i = 0; i < n; i++) {
            double y = tendencia.get(i).pedidos();
            sx += i; sy += y; sxy += i * y; sxx += (double) i * i;
        }
        double pendiente = (n * sxy - sx * sy) / (n * sxx - sx * sx);
        double intercepto = (sy - pendiente * sx) / n;
        double sse = 0;
        for (int i = 0; i < n; i++) {
            double error = tendencia.get(i).pedidos() - (intercepto + pendiente * i);
            sse += error * error;
        }
        double errorEstandar = Math.sqrt(sse / (n - 2));
        LocalDate inicio = tendencia.get(n - 1).inicio();
        int horizonte = 0;
        for (LocalDate i = siguiente(inicio, g); !i.isAfter(hastaPeriodo) && horizonte < 31; i = siguiente(i, g)) horizonte++;
        if (horizonte == 0) horizonte = switch (g) { case HORA -> 0; case DIA -> 7; case SEMANA -> 4; case MES -> 3; };
        List<PuntoPronostico> puntos = new ArrayList<>();
        for (int k = 1; k <= horizonte; k++) {
            inicio = siguiente(inicio, g);
            double valor = Math.max(0, intercepto + pendiente * (n - 1 + k));
            puntos.add(new PuntoPronostico(etiqueta(inicio, g), inicio, redondear(valor),
                redondear(Math.max(0, valor - errorEstandar)), redondear(valor + errorEstandar)));
        }
        return puntos;
    }

    // ===================== Embudo, prioridad y rankings =====================

    private static List<EtapaEmbudo> embudo(List<Pedido> pedidos, Map<Integer, Map<EstadoPedido, LocalDateTime>> historial) {
        List<EtapaEmbudo> etapas = new ArrayList<>();
        for (EstadoPedido etapa : FLUJO) {
            long alcanzaron = pedidos.stream().filter(p -> alcanzo(p, etapa, historial)).count();
            etapas.add(new EtapaEmbudo(etapa.name(), alcanzaron));
        }
        return etapas;
    }

    /** Llegó a la etapa si su historial lo registra o si su estado actual está en esa etapa o más adelante. */
    private static boolean alcanzo(Pedido p, EstadoPedido etapa, Map<Integer, Map<EstadoPedido, LocalDateTime>> historial) {
        if (etapa == EstadoPedido.RECIBIDO) return true;
        if (momento(historial, p, etapa) != null) return true;
        return p.getEstado() != EstadoPedido.CANCELADO && FLUJO.indexOf(p.getEstado()) >= FLUJO.indexOf(etapa);
    }

    private static List<Conteo> porPrioridad(List<Pedido> pedidos) {
        List<Conteo> conteos = new ArrayList<>();
        for (PrioridadPedido prioridad : List.of(PrioridadPedido.ALTA, PrioridadPedido.MEDIA, PrioridadPedido.BAJA)) {
            conteos.add(new Conteo(prioridad.name(), pedidos.stream().filter(p -> p.getPrioridad() == prioridad).count()));
        }
        return conteos;
    }

    private static List<ProductoTop> topProductos(List<Pedido> pedidos) {
        record Acumulado(String nombre, String unidad, BigDecimal cantidad, BigDecimal ingresos) {
            Acumulado sumar(DetallePedido d) {
                return new Acumulado(nombre, unidad, cantidad.add(d.getCantidad() == null ? BigDecimal.ZERO : d.getCantidad()), ingresos.add(importe(d)));
            }
        }
        Map<Integer, Acumulado> porProducto = new LinkedHashMap<>();
        pedidos.stream().filter(p -> p.getEstado() != EstadoPedido.CANCELADO && p.getDetalles() != null)
            .flatMap(p -> p.getDetalles().stream()).filter(d -> d.getEstado() == Estado.ACTIVO && d.getProducto() != null)
            .forEach(d -> porProducto.merge(d.getProducto().getIdProducto(),
                new Acumulado(d.getProducto().getNombre(), d.getProducto().getUnidadMedida(), BigDecimal.ZERO, BigDecimal.ZERO).sumar(d),
                (a, b) -> new Acumulado(a.nombre(), a.unidad(), a.cantidad().add(b.cantidad()), a.ingresos().add(b.ingresos()))));
        return porProducto.values().stream().sorted(Comparator.comparing(Acumulado::ingresos).reversed()).limit(TOP)
            .map(a -> new ProductoTop(a.nombre(), a.unidad(), a.cantidad(), a.ingresos().setScale(2, RoundingMode.HALF_UP))).toList();
    }

    private static List<ClienteTop> topClientes(List<Pedido> pedidos) {
        return pedidos.stream().filter(p -> p.getEstado() != EstadoPedido.CANCELADO && p.getCliente() != null)
            .collect(Collectors.groupingBy(p -> p.getCliente().getIdCliente()))
            .values().stream()
            .map(grupo -> new ClienteTop(grupo.get(0).getCliente().getRazonSocial(), grupo.size(),
                ingresos(grupo).setScale(2, RoundingMode.HALF_UP)))
            .sorted(Comparator.comparing(ClienteTop::ingresos).reversed()).limit(TOP).toList();
    }

    // ===================== Mapa de calor y tiempos por etapa =====================

    /** Día de la semana × hora en que se RECIBIÓ cada pedido (según su historial; sin historial no se ubica). */
    private static long[][] mapaCalor(List<Pedido> pedidos, Map<Integer, Map<EstadoPedido, LocalDateTime>> historial) {
        long[][] mapa = new long[7][24];
        for (Pedido p : pedidos) {
            LocalDateTime recibido = momento(historial, p, EstadoPedido.RECIBIDO);
            if (recibido != null) mapa[recibido.getDayOfWeek().getValue() - 1][recibido.getHour()]++;
        }
        return mapa;
    }

    private static List<TiempoEtapa> tiemposEtapa(List<Pedido> pedidos, Map<Integer, Map<EstadoPedido, LocalDateTime>> historial) {
        List<TiempoEtapa> tiempos = new ArrayList<>();
        for (int i = 0; i < FLUJO.size() - 1; i++) {
            EstadoPedido desde = FLUJO.get(i);
            EstadoPedido hasta = FLUJO.get(i + 1);
            List<Double> horas = pedidos.stream()
                .map(p -> horasEntre(momento(historial, p, desde), momento(historial, p, hasta)))
                .filter(h -> h != null).sorted().toList();
            if (horas.isEmpty()) continue;
            double promedio = horas.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            int m = horas.size();
            double mediana = m % 2 == 1 ? horas.get(m / 2) : (horas.get(m / 2 - 1) + horas.get(m / 2)) / 2;
            tiempos.add(new TiempoEtapa(desde.name(), hasta.name(), redondear(promedio), redondear(mediana), m));
        }
        return tiempos;
    }

    // ===================== Hallazgos automáticos =====================

    private static List<Hallazgo> hallazgos(Indicadores ind, List<TiempoEtapa> tiempos, long[][] mapa, List<ProductoTop> productos,
            List<ClienteTop> clientes, List<PuntoPronostico> pronostico, Granularidad g, int totalPedidos) {
        List<Hallazgo> lista = new ArrayList<>();
        if (totalPedidos == 0) {
            lista.add(new Hallazgo("info", "Sin pedidos en el periodo", "Amplía el rango de fechas para ver tendencias y comparaciones."));
            return lista;
        }
        Indicador pedidos = ind.pedidos();
        if (pedidos.anterior() != null && pedidos.anterior() > 0) {
            double variacion = 100 * (pedidos.actual() - pedidos.anterior()) / pedidos.anterior();
            if (Math.abs(variacion) >= 5) {
                lista.add(new Hallazgo(variacion > 0 ? "positivo" : "alerta",
                    String.format(ES, "Los pedidos %s un %.0f %%", variacion > 0 ? "crecieron" : "cayeron", Math.abs(variacion)),
                    String.format(ES, "%.0f pedidos frente a %.0f del periodo anterior de la misma duración.", pedidos.actual(), pedidos.anterior())));
            }
        }
        if (tiempos.size() >= 2) {
            TiempoEtapa lenta = tiempos.stream().max(Comparator.comparingDouble(TiempoEtapa::horasPromedio)).orElseThrow();
            double total = tiempos.stream().mapToDouble(TiempoEtapa::horasPromedio).sum();
            lista.add(new Hallazgo("alerta", "Cuello de botella: " + nombreEstado(lenta.desde()) + " → " + nombreEstado(lenta.hasta()),
                String.format(ES, "Esta etapa toma en promedio %s (mediana %s), el %.0f %% del tiempo total del flujo.",
                    duracion(lenta.horasPromedio()), duracion(lenta.horasMediana()), total == 0 ? 0 : 100 * lenta.horasPromedio() / total)));
        }
        Optional<int[]> pico = picoDemanda(mapa);
        long ubicados = java.util.Arrays.stream(mapa).flatMapToLong(java.util.Arrays::stream).sum();
        if (pico.isPresent() && ubicados >= 10) {
            int[] celda = pico.get();
            String dia = DayOfWeek.of(celda[0] + 1).getDisplayName(TextStyle.FULL, ES);
            lista.add(new Hallazgo("info", String.format(ES, "Mayor demanda: %s de %02d:00 a %02d:00", dia, celda[1], celda[1] + 1),
                String.format(ES, "Esa franja concentra el %.0f %% de los pedidos recibidos; conviene reforzar la atención en ese horario.",
                    100.0 * mapa[celda[0]][celda[1]] / ubicados)));
        }
        BigDecimal ingresosTotales = productos.stream().map(ProductoTop::ingresos).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (!productos.isEmpty() && ingresosTotales.signum() > 0) {
            ProductoTop estrella = productos.get(0);
            lista.add(new Hallazgo("positivo", "Producto estrella: " + estrella.nombre(),
                String.format(ES, "Genera el %.0f %% de los ingresos del periodo.", 100 * estrella.ingresos().doubleValue() / ingresosTotales.doubleValue())));
        }
        BigDecimal totalClientes = clientes.stream().map(ClienteTop::ingresos).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (clientes.size() >= 4 && totalClientes.signum() > 0) {
            double top3 = clientes.stream().limit(3).mapToDouble(c -> c.ingresos().doubleValue()).sum() / totalClientes.doubleValue() * 100;
            if (top3 >= 50) {
                lista.add(new Hallazgo("alerta", "Dependencia de pocos clientes",
                    String.format(ES, "Los 3 clientes principales concentran el %.0f %% de los ingresos del ranking.", top3)));
            }
        }
        Double aTiempo = ind.entregaATiempo().actual();
        if (aTiempo != null) {
            lista.add(new Hallazgo(aTiempo >= 90 ? "positivo" : "alerta",
                String.format(ES, "%.0f %% de entregas a tiempo", aTiempo),
                aTiempo >= 90 ? "El cumplimiento de la fecha estimada es alto." : "Revisa la planificación: varias entregas superan la fecha estimada."));
        }
        Double cancelacion = ind.tasaCancelacion().actual();
        if (cancelacion != null && cancelacion >= 10) {
            lista.add(new Hallazgo("alerta", String.format(ES, "Cancelación elevada: %.0f %%", cancelacion),
                "Más de 1 de cada 10 pedidos se cancela; conviene revisar los motivos registrados en el seguimiento."));
        }
        if (!pronostico.isEmpty()) {
            double proyectados = pronostico.stream().mapToDouble(PuntoPronostico::pedidos).sum();
            String unidad = switch (g) { case HORA -> "las próximas horas"; case DIA -> pronostico.size() + " días"; case SEMANA -> pronostico.size() + " semanas"; case MES -> pronostico.size() + " meses"; };
            lista.add(new Hallazgo("info", String.format(ES, "Proyección: ~%.0f pedidos en %s", proyectados, unidad),
                "Estimación por regresión lineal sobre la tendencia del periodo; úsala como referencia, no como meta."));
        }
        return lista;
    }

    private static Optional<int[]> picoDemanda(long[][] mapa) {
        int[] mejor = null;
        for (int d = 0; d < 7; d++)
            for (int h = 0; h < 24; h++)
                if (mapa[d][h] > 0 && (mejor == null || mapa[d][h] > mapa[mejor[0]][mejor[1]])) mejor = new int[] { d, h };
        return Optional.ofNullable(mejor);
    }

    // ===================== Utilidades =====================

    private static LocalDateTime momento(Map<Integer, Map<EstadoPedido, LocalDateTime>> historial, Pedido p, EstadoPedido estado) {
        Map<EstadoPedido, LocalDateTime> h = historial.get(p.getIdPedido());
        return h == null ? null : h.get(estado);
    }

    private static Double horasEntre(LocalDateTime inicio, LocalDateTime fin) {
        if (inicio == null || fin == null || fin.isBefore(inicio)) return null;
        return Duration.between(inicio, fin).toMinutes() / 60.0;
    }

    static String nombreEstado(String estado) {
        return switch (estado) {
            case "RECIBIDO" -> "Recibido";
            case "EN_PREPARACION" -> "En preparación";
            case "DESPACHADO" -> "Despachado";
            case "ENTREGADO" -> "Entregado";
            default -> estado;
        };
    }

    static String duracion(double horas) {
        return horas >= 48 ? String.format(ES, "%.1f días", horas / 24) : String.format(ES, "%.1f h", horas);
    }

    private static Double redondear(Double valor) {
        return valor == null || valor.isNaN() || valor.isInfinite() ? null : Math.round(valor * 100) / 100.0;
    }
}
