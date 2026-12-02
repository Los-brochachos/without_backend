package com.without.without_backend.services.analitica;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Conteo;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Hallazgo;
import com.without.without_backend.dto.analitica.AnaliticaPedidosResponse.Periodo;
import com.without.without_backend.dto.analitica.TableroResponse;
import com.without.without_backend.dto.analitica.TableroResponse.Fila;
import com.without.without_backend.dto.analitica.TableroResponse.Formato;
import com.without.without_backend.dto.analitica.TableroResponse.Kpi;
import com.without.without_backend.dto.analitica.TableroResponse.Punto;
import com.without.without_backend.dto.analitica.TableroResponse.Ranking;
import com.without.without_backend.dto.analitica.TableroResponse.Serie;
import com.without.without_backend.entities.atencion.Atencion;
import com.without.without_backend.entities.cisterna.Falla;
import com.without.without_backend.entities.cisterna.HistorialMantenimiento;
import com.without.without_backend.entities.trabajador.Trabajador;
import com.without.without_backend.repositories.atencion.AtencionRepository;
import com.without.without_backend.repositories.cisterna.FallaRepository;
import com.without.without_backend.repositories.cisterna.HistorialMantenimientoRepository;
import com.without.without_backend.services.analitica.AnaliticaService.Granularidad;
import com.without.without_backend.utils.atencion.EstadoAtencion;
import com.without.without_backend.utils.cisterna.EstadoFalla;

import lombok.RequiredArgsConstructor;

/** Analítica de atenciones (por fecha programada) y de fallas (por fecha de reporte). Solo lectura. */
@Service
@RequiredArgsConstructor
public class TableroService {

    /** Minutos de gracia: iniciar hasta 15 min después de lo programado cuenta como puntual. */
    static final int TOLERANCIA_MIN = 15;
    private static final int TOP = 8;

    private final AtencionRepository atenciones;
    private final FallaRepository fallas;
    private final HistorialMantenimientoRepository mantenimientos;

    // ===================== ATENCIONES =====================

    @Transactional(readOnly = true)
    public TableroResponse atenciones(LocalDate desde, LocalDate hasta) {
        Rango r = rango(desde, hasta);
        LocalDateTime ahora = LocalDateTime.now(AnaliticaService.LIMA);
        List<Atencion> todas = atenciones
            .findByFechaInicioProgramadaGreaterThanEqualAndFechaInicioProgramadaLessThan(r.inicioAnterior(), r.fin());
        List<Atencion> act = todas.stream().filter(a -> !a.getFechaInicioProgramada().isBefore(r.inicio())).toList();
        List<Atencion> ant = todas.stream().filter(a -> a.getFechaInicioProgramada().isBefore(r.inicio())).toList();
        long vencidas = act.stream().filter(a -> a.getEstado() == EstadoAtencion.PROGRAMADA
            && a.getFechaFinProgramada() != null && a.getFechaFinProgramada().isBefore(ahora)).count();

        List<Kpi> kpis = List.of(
            kpi("Atenciones", "pi pi-calendar", Formato.NUMERO, act, ant, l -> (double) l.size(), "NEUTRO", "Programadas en el periodo"),
            kpi("Puntualidad", "pi pi-stopwatch", Formato.PORCENTAJE, act, ant, TableroService::puntualidad, "SUBE",
                "Iniciadas con hasta " + TOLERANCIA_MIN + " min de tolerancia"),
            kpi("Retraso de inicio", "pi pi-clock", Formato.MINUTOS, act, ant, l -> promedio(l, TableroService::retrasoMin), "BAJA",
                "Promedio sobre lo programado"),
            kpi("Duración", "pi pi-hourglass", Formato.HORAS, act, ant, l -> promedio(l, TableroService::duracionHoras), "NEUTRO",
                "Promedio de las finalizadas"),
            kpi("Cancelación", "pi pi-times-circle", Formato.PORCENTAJE, act, ant,
                l -> porcentaje(l, a -> a.getEstado() == EstadoAtencion.CANCELADA), "BAJA", "Atenciones canceladas"),
            new Kpi("Vencidas", "pi pi-exclamation-circle", Formato.NUMERO, (double) vencidas, null, "BAJA", "Su horario pasó y no se iniciaron"));

        List<Serie> series = List.of(
            new Serie("Atenciones por periodo", "Según su fecha de inicio programada.", "linea", Formato.NUMERO,
                serie(act, Atencion::getFechaInicioProgramada, r, a -> 1)),
            new Serie("Canceladas por periodo", "Muestra cuándo se concentran las cancelaciones.", "barras", Formato.NUMERO,
                serie(act, Atencion::getFechaInicioProgramada, r, a -> a.getEstado() == EstadoAtencion.CANCELADA ? 1 : 0)));

        List<Fila> conductores = ranking(act, a -> a.getConductor().getIdTrabajador(),
            g -> nombre(g.get(0).getConductor().getTrabajador()), List::size, g -> {
                long fin = g.stream().filter(a -> a.getEstado() == EstadoAtencion.FINALIZADA).count();
                Double p = puntualidad(g);
                return fin + (fin == 1 ? " finalizada" : " finalizadas") + (p == null ? "" : txt(" · %.0f %% puntual", p));
            });
        List<Fila> cisternas = ranking(act, a -> a.getCisterna().getIdCisterna(), g -> g.get(0).getCisterna().getNombre(), List::size,
            g -> txt("%.1f h en ruta", g.stream().map(TableroService::duracionHoras).filter(Objects::nonNull).mapToDouble(Double::doubleValue).sum()));

        long[][] mapa = mapa(act, Atencion::getFechaInicioProgramada);
        List<Hallazgo> hallazgos = new ArrayList<>();
        if (act.isEmpty()) {
            hallazgos.add(sinDatos());
        } else {
            comparar(hallazgos, "Las atenciones", kpis.get(0), true);
            if (vencidas > 0) {
                hallazgos.add(new Hallazgo("alerta", vencidas + (vencidas == 1 ? " atención vencida" : " atenciones vencidas"),
                    "Siguen como programadas aunque su horario ya terminó: inícialas, reprográmalas o cancélalas."));
            }
            Double puntual = kpis.get(1).actual();
            if (puntual != null) {
                hallazgos.add(new Hallazgo(puntual >= 85 ? "positivo" : "alerta", txt("%.0f %% de puntualidad", puntual),
                    txt("Iniciadas dentro de los %d minutos de tolerancia. Retraso promedio: %.0f min.", TOLERANCIA_MIN, kpis.get(2).actual())));
            }
            Double cancelacion = kpis.get(4).actual();
            if (cancelacion != null && cancelacion >= 15) {
                hallazgos.add(new Hallazgo("alerta", txt("Cancelación elevada: %.0f %%", cancelacion),
                    "Revisa los motivos y la disponibilidad de conductores y cisternas."));
            }
            if (conductores.size() > 1) {
                Fila c = conductores.get(0);
                hallazgos.add(new Hallazgo("info", "Mayor carga: " + c.nombre(),
                    txt("Tiene %.0f de %d atenciones (%.0f %%). Útil para equilibrar la programación.", c.valor(), act.size(), 100 * c.valor() / act.size())));
            }
            pico(hallazgos, mapa, "atenciones");
        }
        return new TableroResponse(r.periodo(), kpis, series, estados(EstadoAtencion.values(), act, Atencion::getEstado), List.of(
            new Ranking("Conductores", "Atenciones asignadas y puntualidad.", Formato.NUMERO, conductores),
            new Ranking("Cisternas más usadas", "Atenciones asignadas y horas reales en ruta.", Formato.NUMERO, cisternas)), mapa, hallazgos);
    }

    /** Minutos de retraso al iniciar; adelantarse cuenta como 0. Null si no se inició o se canceló. */
    static Double retrasoMin(Atencion a) {
        if (a.getFechaInicio() == null || a.getEstado() == EstadoAtencion.CANCELADA) return null;
        return Math.max(0.0, Duration.between(a.getFechaInicioProgramada(), a.getFechaInicio()).toMinutes());
    }

    static Double duracionHoras(Atencion a) {
        if (a.getEstado() != EstadoAtencion.FINALIZADA || a.getFechaInicio() == null || a.getFechaFin() == null
            || a.getFechaFin().isBefore(a.getFechaInicio())) return null;
        return Duration.between(a.getFechaInicio(), a.getFechaFin()).toMinutes() / 60.0;
    }

    static Double puntualidad(List<Atencion> lista) {
        List<Double> retrasos = lista.stream().map(TableroService::retrasoMin).filter(Objects::nonNull).toList();
        return retrasos.isEmpty() ? null : 100.0 * retrasos.stream().filter(m -> m <= TOLERANCIA_MIN).count() / retrasos.size();
    }

    // ===================== FALLAS =====================

    @Transactional(readOnly = true)
    public TableroResponse fallas(LocalDate desde, LocalDate hasta) {
        Rango r = rango(desde, hasta);
        List<Falla> todas = fallas.findByFechaHoraGreaterThanEqualAndFechaHoraLessThan(r.inicioAnterior(), r.fin());
        List<Falla> act = todas.stream().filter(f -> !f.getFechaHora().isBefore(r.inicio())).toList();
        List<Falla> ant = todas.stream().filter(f -> f.getFechaHora().isBefore(r.inicio())).toList();
        // Último mantenimiento de cada falla = momento de la reparación (el sistema exige registrarlo para resolverla).
        Map<Integer, LocalDateTime> reparada = new HashMap<>();
        mantenimientos.findByFalla_FechaHoraGreaterThanEqualAndFalla_FechaHoraLessThan(r.inicioAnterior(), r.fin()).forEach(h -> {
            if (h.getFecha() != null) reparada.merge(h.getFalla().getIdFalla(), h.getFecha(), (x, y) -> x.isAfter(y) ? x : y);
        });
        // El costo se imputa a la fecha del mantenimiento, no a la de la falla.
        List<HistorialMantenimiento> gastos = mantenimientos.findByFechaGreaterThanEqualAndFechaLessThan(r.inicioAnterior(), r.fin());
        List<HistorialMantenimiento> gastoAct = gastos.stream().filter(h -> !h.getFecha().isBefore(r.inicio())).toList();
        List<HistorialMantenimiento> gastoAnt = gastos.stream().filter(h -> h.getFecha().isBefore(r.inicio())).toList();
        long abiertas = act.stream().filter(f -> f.getEstado() != EstadoFalla.RESUELTA).count();
        Function<List<Falla>, Double> reparacion = l -> promedio(l, f -> horasReparacion(f, reparada));

        List<Kpi> kpis = List.of(
            kpi("Fallas", "pi pi-exclamation-triangle", Formato.NUMERO, act, ant, l -> (double) l.size(), "BAJA", "Reportadas en el periodo"),
            new Kpi("Abiertas", "pi pi-inbox", Formato.NUMERO, (double) abiertas, null, "BAJA", "Pendientes o en reparación"),
            kpi("Resueltas", "pi pi-check-circle", Formato.PORCENTAJE, act, ant, l -> porcentaje(l, f -> f.getEstado() == EstadoFalla.RESUELTA),
                "SUBE", "De las reportadas en el periodo"),
            kpi("Reparación (MTTR)", "pi pi-wrench", Formato.HORAS, act, ant, reparacion, "BAJA", "Del reporte al último mantenimiento"),
            kpi("Entre fallas (MTBF)", "pi pi-history", Formato.DIAS, act, ant, TableroService::diasEntreFallas, "SUBE", "Promedio en la misma cisterna"),
            kpi("Costo", "pi pi-wallet", Formato.SOLES, gastoAct, gastoAnt, l -> l.stream().mapToDouble(TableroService::costo).sum(), "BAJA",
                "Mantenimientos del periodo"));

        List<Serie> series = List.of(
            new Serie("Fallas por periodo", "Según su fecha de reporte.", "linea", Formato.NUMERO, serie(act, Falla::getFechaHora, r, f -> 1)),
            new Serie("Costo de mantenimiento", "Según la fecha de cada mantenimiento.", "barras", Formato.SOLES,
                serie(gastoAct, HistorialMantenimiento::getFecha, r, TableroService::costo)));

        List<Fila> porCisterna = ranking(act, f -> f.getCisterna().getIdCisterna(), g -> g.get(0).getCisterna().getNombre(), List::size, g -> {
            long n = g.stream().filter(f -> f.getEstado() != EstadoFalla.RESUELTA).count();
            return n == 0 ? "todas resueltas" : n + (n == 1 ? " abierta" : " abiertas");
        });
        List<Fila> porCosto = ranking(gastoAct, h -> h.getFalla().getCisterna().getIdCisterna(), g -> g.get(0).getFalla().getCisterna().getNombre(),
            g -> g.stream().mapToDouble(TableroService::costo).sum(), g -> g.size() + (g.size() == 1 ? " mantenimiento" : " mantenimientos"));
        List<Fila> tecnicos = ranking(act, f -> f.getTecnico().getIdTrabajador(), g -> nombre(g.get(0).getTecnico().getTrabajador()), List::size, g -> {
            long n = g.stream().filter(f -> f.getEstado() == EstadoFalla.RESUELTA).count();
            Double h = reparacion.apply(g);
            return n + (n == 1 ? " resuelta" : " resueltas") + (h == null ? "" : txt(" · %.1f h de reparación", h));
        });

        long[][] mapa = mapa(act, Falla::getFechaHora);
        List<Hallazgo> hallazgos = new ArrayList<>();
        if (act.isEmpty()) {
            hallazgos.add(sinDatos());
        } else {
            comparar(hallazgos, "Las fallas", kpis.get(0), false);
            if (abiertas > 0) {
                hallazgos.add(new Hallazgo("alerta", abiertas + (abiertas == 1 ? " falla abierta" : " fallas abiertas"),
                    "Pendientes o en reparación: revisa si esas cisternas tienen atenciones programadas."));
            }
            Fila critica = porCisterna.get(0);
            if (critica.valor() >= 2) {
                hallazgos.add(new Hallazgo("alerta", "Cisterna crítica: " + critica.nombre(),
                    txt("Acumula %.0f fallas (%.0f %% del total); candidata a mantenimiento preventivo.", critica.valor(), 100 * critica.valor() / act.size())));
            }
            Double horas = kpis.get(3).actual();
            if (horas != null) {
                hallazgos.add(new Hallazgo("info", "Reparación promedio: " + AnaliticaService.duracion(horas),
                    "Desde el reporte hasta el último mantenimiento de las fallas resueltas."));
            }
            Double resueltas = kpis.get(2).actual();
            if (resueltas != null && resueltas >= 80) {
                hallazgos.add(new Hallazgo("positivo", txt("%.0f %% de fallas resueltas", resueltas), "Las reparaciones del periodo están al día."));
            }
            if (!porCosto.isEmpty() && porCosto.get(0).valor() > 0) {
                hallazgos.add(new Hallazgo("info", "Mayor gasto: " + porCosto.get(0).nombre(),
                    txt("Concentra el %.0f %% del costo de mantenimiento del periodo.", 100 * porCosto.get(0).valor() / kpis.get(5).actual())));
            }
            pico(hallazgos, mapa, "fallas");
        }
        return new TableroResponse(r.periodo(), kpis, series, estados(EstadoFalla.values(), act, Falla::getEstado), List.of(
            new Ranking("Cisternas con más fallas", "Candidatas a mantenimiento preventivo.", Formato.NUMERO, porCisterna),
            new Ranking("Costo por cisterna", "Mantenimientos del periodo.", Formato.SOLES, porCosto),
            new Ranking("Técnicos", "Fallas a su cargo.", Formato.NUMERO, tecnicos)), mapa, hallazgos);
    }

    private static double costo(HistorialMantenimiento h) {
        return h.getCosto() == null ? 0 : h.getCosto().doubleValue();
    }

    private static Double horasReparacion(Falla f, Map<Integer, LocalDateTime> reparada) {
        LocalDateTime fin = reparada.get(f.getIdFalla());
        if (f.getEstado() != EstadoFalla.RESUELTA || fin == null || fin.isBefore(f.getFechaHora())) return null;
        return Duration.between(f.getFechaHora(), fin).toMinutes() / 60.0;
    }

    /** MTBF: días promedio entre fallas consecutivas de una misma cisterna. Null si ninguna se repite. */
    static Double diasEntreFallas(List<Falla> lista) {
        List<Double> intervalos = new ArrayList<>();
        lista.stream().collect(Collectors.groupingBy(f -> f.getCisterna().getIdCisterna())).values().forEach(g -> {
            List<LocalDateTime> fechas = g.stream().map(Falla::getFechaHora).sorted().toList();
            for (int i = 1; i < fechas.size(); i++) intervalos.add(Duration.between(fechas.get(i - 1), fechas.get(i)).toMinutes() / 1440.0);
        });
        return promedio(intervalos, x -> x);
    }

    // ===================== COMÚN =====================

    private record Rango(LocalDate desde, LocalDate hasta, LocalDate desdeAnterior, Granularidad granularidad) {
        LocalDateTime inicio() { return desde.atStartOfDay(); }
        LocalDateTime fin() { return hasta.plusDays(1).atStartOfDay(); }
        LocalDateTime inicioAnterior() { return desdeAnterior.atStartOfDay(); }
        Periodo periodo() { return new Periodo(desde, hasta, granularidad.name(), desdeAnterior, desde.minusDays(1)); }
    }

    private static Rango rango(LocalDate desdeParam, LocalDate hastaParam) {
        LocalDate hasta = hastaParam != null ? hastaParam : LocalDate.now(AnaliticaService.LIMA);
        LocalDate desde = desdeParam != null ? desdeParam : hasta.minusDays(AnaliticaService.DIAS_POR_DEFECTO - 1L);
        if (desde.isAfter(hasta)) throw new IllegalArgumentException("La fecha inicial no puede ser posterior a la final.");
        long dias = ChronoUnit.DAYS.between(desde, hasta) + 1;
        if (dias > AnaliticaService.MAX_DIAS) throw new IllegalArgumentException("El periodo máximo es de 3 años.");
        return new Rango(desde, hasta, desde.minusDays(dias), AnaliticaService.granularidadDe(dias));
    }

    private static <T> Kpi kpi(String titulo, String icono, Formato formato, List<T> act, List<T> ant,
            Function<List<T>, Double> medida, String mejora, String ayuda) {
        return new Kpi(titulo, icono, formato, medida.apply(act), ant.isEmpty() ? null : medida.apply(ant), mejora, ayuda);
    }

    private static <T> Double promedio(List<T> lista, Function<T, Double> valor) {
        List<Double> valores = lista.stream().map(valor).filter(Objects::nonNull).toList();
        if (valores.isEmpty()) return null;
        return valores.stream().mapToDouble(Double::doubleValue).sum() / valores.size();
    }

    private static <T> Double porcentaje(List<T> lista, Predicate<T> cumple) {
        if (lista.isEmpty()) return null;
        return 100.0 * lista.stream().filter(cumple).count() / lista.size();
    }

    private static <T> List<Punto> serie(List<T> lista, Function<T, LocalDateTime> fecha, Rango r, ToDoubleFunction<T> valor) {
        List<Punto> puntos = new ArrayList<>();
        Granularidad g = r.granularidad();
        if (g == Granularidad.HORA) {
            for (int h = 0; h < 24; h++) {
                int hora = h;
                puntos.add(new Punto(txt("%02d:00", h), lista.stream().filter(x -> fecha.apply(x).getHour() == hora).mapToDouble(valor).sum()));
            }
            return puntos;
        }
        Map<LocalDate, Double> suma = lista.stream().collect(Collectors.groupingBy(
            x -> AnaliticaService.inicioDe(fecha.apply(x).toLocalDate(), g), Collectors.summingDouble(valor)));
        for (LocalDate i = AnaliticaService.inicioDe(r.desde(), g); !i.isAfter(r.hasta()); i = AnaliticaService.siguiente(i, g)) {
            puntos.add(new Punto(AnaliticaService.etiqueta(i, g), suma.getOrDefault(i, 0.0)));
        }
        return puntos;
    }

    private static <T> List<Fila> ranking(List<T> lista, Function<T, Integer> clave, Function<List<T>, String> nombre,
            ToDoubleFunction<List<T>> valor, Function<List<T>, String> detalle) {
        return lista.stream().collect(Collectors.groupingBy(clave)).values().stream()
            .map(g -> new Fila(nombre.apply(g), valor.applyAsDouble(g), detalle.apply(g)))
            .sorted(Comparator.comparingDouble(Fila::valor).reversed().thenComparing(Fila::nombre)).limit(TOP).toList();
    }

    private static <T, E extends Enum<E>> List<Conteo> estados(E[] valores, List<T> lista, Function<T, E> estado) {
        return Arrays.stream(valores).map(e -> new Conteo(e.name(), lista.stream().filter(x -> estado.apply(x) == e).count())).toList();
    }

    private static <T> long[][] mapa(List<T> lista, Function<T, LocalDateTime> fecha) {
        long[][] mapa = new long[7][24];
        for (T x : lista) mapa[fecha.apply(x).getDayOfWeek().getValue() - 1][fecha.apply(x).getHour()]++;
        return mapa;
    }

    private static String nombre(Trabajador t) {
        return t.getNombres() + " " + t.getApellidos();
    }

    private static String txt(String formato, Object... valores) {
        return String.format(AnaliticaService.ES, formato, valores);
    }

    private static Hallazgo sinDatos() {
        return new Hallazgo("info", "Sin registros en el periodo", "Amplía el rango de fechas para ver tendencias y comparaciones.");
    }

    private static void comparar(List<Hallazgo> lista, String sujeto, Kpi total, boolean subirEsBueno) {
        if (total.anterior() == null || total.anterior() == 0) return;
        double v = 100 * (total.actual() - total.anterior()) / total.anterior();
        if (Math.abs(v) < 5) return;
        lista.add(new Hallazgo((v > 0) == subirEsBueno ? "positivo" : "alerta",
            txt("%s %s un %.0f %%", sujeto, v > 0 ? "aumentaron" : "disminuyeron", Math.abs(v)),
            txt("%.0f frente a %.0f del periodo anterior de la misma duración.", total.actual(), total.anterior())));
    }

    /** Franja día × hora con más registros (solo si hay al menos 10 en total). */
    private static void pico(List<Hallazgo> lista, long[][] mapa, String que) {
        int dia = 0;
        int hora = 0;
        long total = 0;
        for (int d = 0; d < 7; d++) {
            for (int h = 0; h < 24; h++) {
                total += mapa[d][h];
                if (mapa[d][h] > mapa[dia][hora]) { dia = d; hora = h; }
            }
        }
        if (total < 10) return;
        lista.add(new Hallazgo("info", txt("Más %s: %s de %02d:00 a %02d:00", que,
            DayOfWeek.of(dia + 1).getDisplayName(TextStyle.FULL, AnaliticaService.ES), hora, hora + 1),
            txt("Concentra el %.0f %% del periodo.", 100.0 * mapa[dia][hora] / total)));
    }
}
