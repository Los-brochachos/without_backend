package com.without.without_backend.config.seed;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.without.without_backend.entities.atencion.Atencion;
import com.without.without_backend.entities.cisterna.Cisterna;
import com.without.without_backend.entities.cisterna.Falla;
import com.without.without_backend.entities.cisterna.HistorialMantenimiento;
import com.without.without_backend.entities.cliente.Cliente;
import com.without.without_backend.entities.pedido.DetallePedido;
import com.without.without_backend.entities.pedido.Pedido;
import com.without.without_backend.entities.pedido.Producto;
import com.without.without_backend.entities.pedido.SeguimientoPedido;
import com.without.without_backend.entities.trabajador.Conductor;
import com.without.without_backend.entities.trabajador.Programador;
import com.without.without_backend.entities.trabajador.Tecnico;
import com.without.without_backend.utils.Estado;
import com.without.without_backend.utils.RolesEnum;
import com.without.without_backend.utils.atencion.EstadoAtencion;
import com.without.without_backend.utils.cisterna.EstadoFalla;
import com.without.without_backend.utils.pedido.EstadoPedido;
import com.without.without_backend.utils.pedido.PrioridadPedido;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Historial de los últimos 12 meses (pedidos, atenciones, fallas y mantenimientos) para que la Analítica tenga datos
 * con patrones reales: crecimiento, más demanda en invierno, picos por la mañana, cuello de botella en preparación,
 * retrasos al iniciar atenciones, cisternas que fallan más y reparaciones de distinto costo.
 *
 * - Solo registros ya cerrados y con más de 7 días: no aparecen en las colas operativas.
 * - Usa clientes, productos, conductores, programadores, técnicos y cisternas existentes (nunca el SUPERADMIN);
 *   no crea cuentas ni recursos. Un conductor o cisterna no queda con dos atenciones a la vez.
 * - Aleatorio con semilla fija. Se ejecuta UNA vez: lo detecta por la MARCA.
 * - Una sola transacción: si algo falla se deshace todo y la aplicación arranca igual (queda en el log).
 * - Solo si application.demo.historial-analitica=true. Por defecto: activo en dev, DESACTIVADO en prod.
 */
@Component
@Profile({"dev", "prod"})
@Order(3)
@RequiredArgsConstructor
@Slf4j
public class HistorialAnaliticaSeeder implements CommandLineRunner {

    static final String MARCA = "Histórico de demostración (analítica)";
    private static final ZoneId LIMA = ZoneId.of("America/Lima");
    /** Peso de cada día de la semana (lunes … domingo). */
    private static final double[] PESO_DIA = { 1.5, 1.3, 1.2, 1.1, 1.0, 0.45, 0.15 };
    /** Horas de recepción posibles y su peso (picos 9–11 h y 15–16 h). */
    private static final int[] HORAS = { 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18 };
    private static final double[] PESO_HORA = { 0.4, 1.0, 2.2, 2.0, 1.4, 0.7, 0.6, 1.0, 1.5, 1.3, 0.8, 0.3 };

    /** Intervalos ocupados por clave "C<id>" (conductor) o "T<id>" (cisterna). */
    private final Map<String, List<LocalDateTime[]>> ocupado = new HashMap<>();
    private List<Conductor> conductores = List.of();
    private List<Programador> programadores = List.of();
    private List<Cisterna> cisternas = List.of();

    private final EntityManager entityManager;
    private final PlatformTransactionManager transacciones;

    @Value("${application.demo.historial-analitica:false}")
    private boolean activo;

    @Override
    public void run(String... args) {
        if (!activo) return;
        try {
            new TransactionTemplate(transacciones).executeWithoutResult(estado -> generar());
        } catch (RuntimeException e) {
            // Datos de demostración: nunca deben impedir que la aplicación arranque.
            log.error("No se generó el historial de analítica (se deshizo todo).", e);
        } finally {
            ocupado.clear();
        }
    }

    private void generar() {
        Long existentes = entityManager.createQuery(
            "select count(s) from SeguimientoPedido s where s.observacion = :marca", Long.class)
            .setParameter("marca", MARCA).getSingleResult();
        if (existentes > 0) return;
        List<Cliente> clientes = entityManager.createQuery(
            "select c from Cliente c where c.usuario.rol = :rol order by c.idCliente", Cliente.class)
            .setParameter("rol", RolesEnum.CLIENTE).getResultList();
        List<Producto> productos = entityManager.createQuery(
            "select p from Producto p where p.estado = :estado order by p.idProducto", Producto.class)
            .setParameter("estado", Estado.ACTIVO).getResultList();
        if (clientes.isEmpty() || productos.isEmpty()) {
            log.warn("Historial de analítica no generado: faltan clientes o productos activos.");
            return;
        }

        conductores = personal("Conductor", Conductor.class, RolesEnum.CONDUCTOR);
        programadores = personal("Programador", Programador.class, RolesEnum.PROGRAMADOR);
        cisternas = entityManager.createQuery("select c from Cisterna c where c.estado = :estado order by c.idCisterna", Cisterna.class)
            .setParameter("estado", Estado.ACTIVO).getResultList();
        // Las atenciones reales ya ocupan a su conductor y cisterna.
        entityManager.createQuery("select a from Atencion a where a.estado <> :cancelada", Atencion.class)
            .setParameter("cancelada", EstadoAtencion.CANCELADA).getResultList().forEach(a -> {
                LocalDateTime inicio = a.getFechaInicio() != null ? a.getFechaInicio() : a.getFechaInicioProgramada();
                LocalDateTime fin = a.getFechaFin() != null ? a.getFechaFin()
                    : a.getFechaFinProgramada() != null ? a.getFechaFinProgramada() : inicio.plusHours(3);
                ocupar(a.getConductor(), a.getCisterna(), inicio, fin);
            });

        Random azar = new Random(2026);
        LocalDate hoy = LocalDate.now(LIMA);
        int creados = 0;
        for (LocalDate dia = hoy.minusDays(365); !dia.isAfter(hoy.minusDays(8)); dia = dia.plusDays(1)) {
            double progreso = 1 - (double) dia.until(hoy).toTotalMonths() / 12; // 0 hace un año … 1 ahora
            double invierno = dia.getMonthValue() >= 6 && dia.getMonthValue() <= 8 ? 1.3 : 1.0;
            double esperado = 1.1 * PESO_DIA[dia.getDayOfWeek().getValue() - 1] * (0.75 + 0.5 * progreso) * invierno;
            int cantidad = poisson(esperado, azar);
            for (int i = 0; i < cantidad; i++) {
                crearPedido(dia, clientes, productos, azar);
                creados++;
            }
        }
        int fallas = crearFallas(hoy, azar);
        log.info("Historial de analítica generado: {} pedidos (con sus atenciones) y {} fallas de los últimos 12 meses.", creados, fallas);
    }

    private void crearPedido(LocalDate dia, List<Cliente> clientes, List<Producto> productos, Random azar) {
        // Pocos clientes concentran muchos pedidos (distribución tipo Pareto).
        Cliente cliente = clientes.get(Math.min(clientes.size() - 1, (int) (clientes.size() * Math.pow(azar.nextDouble(), 2.2))));
        double p = azar.nextDouble();
        PrioridadPedido prioridad = p < 0.2 ? PrioridadPedido.ALTA : p < 0.7 ? PrioridadPedido.MEDIA : PrioridadPedido.BAJA;
        LocalDateTime recibido = dia.atTime(elegirHora(azar), azar.nextInt(60));
        int plazo = prioridad == PrioridadPedido.ALTA ? 1 : prioridad == PrioridadPedido.MEDIA ? 2 : 3;
        boolean cancelado = azar.nextDouble() < 0.08;
        double rapidez = prioridad == PrioridadPedido.ALTA ? 0.6 : 1.0;

        LocalDateTime preparacion = recibido.plusMinutes((long) (60 * rapidez * logNormal(2.5, 0.6, azar)));
        LocalDateTime despacho = enHorario(preparacion.plusMinutes((long) (60 * rapidez * logNormal(20, 0.5, azar))));
        // 72 % de las atenciones inicia a tiempo (0–10 min); el resto se retrasa entre 20 y 90 min.
        LocalDateTime programada = despacho;
        despacho = despacho.plusMinutes(azar.nextDouble() < 0.72 ? azar.nextInt(11) : 20 + azar.nextInt(71));
        LocalDateTime entrega = despacho.plusMinutes((long) (60 * Math.min(6, Math.max(1, logNormal(2.6, 0.35, azar)))));

        Pedido pedido = guardar(Pedido.builder().cliente(cliente).fechaRegistro(dia)
            .fechaEntregaEstimada(dia.plusDays(plazo)).prioridad(prioridad)
            .estado(cancelado ? EstadoPedido.CANCELADO : EstadoPedido.ENTREGADO).build());

        int lineas = 1 + (azar.nextDouble() < 0.35 ? 1 : 0) + (azar.nextDouble() < 0.1 ? 1 : 0);
        for (int l = 0; l < lineas; l++) {
            Producto producto = productos.get(Math.min(productos.size() - 1, (int) (productos.size() * Math.pow(azar.nextDouble(), 1.6))));
            BigDecimal cantidad = BigDecimal.valueOf(5 + azar.nextInt(46) * 5L);
            guardar(DetallePedido.builder().pedido(pedido).producto(producto).cantidad(cantidad)
                .precioUnitario(producto.getPrecioUnitario().setScale(2, RoundingMode.HALF_UP)).estado(Estado.ACTIVO).build());
        }

        seguimiento(pedido, EstadoPedido.RECIBIDO, recibido);
        if (cancelado) {
            boolean preparado = azar.nextBoolean();
            if (preparado) seguimiento(pedido, EstadoPedido.EN_PREPARACION, preparacion);
            if (preparado && azar.nextDouble() < 0.7) atencion(pedido, programada, null, null, azar);
            seguimiento(pedido, EstadoPedido.CANCELADO, (preparado ? preparacion : recibido).plusHours(1 + azar.nextInt(6)));
            return;
        }
        seguimiento(pedido, EstadoPedido.EN_PREPARACION, preparacion);
        seguimiento(pedido, EstadoPedido.DESPACHADO, despacho);
        seguimiento(pedido, EstadoPedido.ENTREGADO, entrega);
        atencion(pedido, programada, despacho, entrega, azar);
    }

    /** Atención FINALIZADA (con inicio y fin reales) o CANCELADA (sin ellos). Si nadie está libre a esa hora, no se crea. */
    private void atencion(Pedido pedido, LocalDateTime programada, LocalDateTime inicio, LocalDateTime fin, Random azar) {
        if (conductores.isEmpty() || cisternas.isEmpty() || programadores.isEmpty()) return;
        boolean cancelada = inicio == null;
        LocalDateTime hasta = cancelada || fin.isBefore(programada.plusHours(3)) ? programada.plusHours(3) : fin;
        Conductor conductor = libre(conductores, c -> "C" + c.getIdTrabajador(), programada, hasta, azar);
        Cisterna cisterna = libre(cisternas, c -> "T" + c.getIdCisterna(), programada, hasta, azar);
        if (conductor == null || cisterna == null) return;
        guardar(Atencion.builder().pedido(pedido).conductor(conductor).cisterna(cisterna)
            .programador(programadores.get(azar.nextInt(programadores.size())))
            .fechaInicioProgramada(programada).fechaFinProgramada(programada.plusHours(3)).fechaInicio(inicio).fechaFin(fin)
            .estado(cancelada ? EstadoAtencion.CANCELADA : EstadoAtencion.FINALIZADA).observaciones(MARCA).build());
        if (!cancelada) ocupar(conductor, cisterna, programada, hasta);
    }

    /** Fallas ya resueltas con su mantenimiento; las dos primeras cisternas fallan más que el resto. */
    private int crearFallas(LocalDate hoy, Random azar) {
        List<Tecnico> tecnicos = personal("Tecnico", Tecnico.class, RolesEnum.TECNICO);
        if (tecnicos.isEmpty() || cisternas.isEmpty()) return 0;
        String[][] tipos = {
            { "Fuga leve en válvula de descarga", "Cambio de empaque y prueba de presión", "280" },
            { "Desgaste de neumáticos", "Reemplazo de neumáticos", "950" },
            { "Lectura irregular del manómetro", "Calibración del manómetro", "160" },
            { "Falla en sistema de frenos", "Cambio de pastillas y purga", "620" },
            { "Sobrecalentamiento del motor", "Cambio de termostato y refrigerante", "480" },
            { "Aislamiento térmico deteriorado", "Reparación del aislamiento", "1400" },
        };
        int total = 50;
        for (int i = 0; i < total; i++) {
            LocalDateTime reporte = hoy.minusDays(9 + azar.nextInt(352)).atTime(6 + azar.nextInt(12), azar.nextInt(60));
            Cisterna cisterna = cisternas.get((int) (cisternas.size() * Math.pow(azar.nextDouble(), 1.9)));
            String[] tipo = tipos[azar.nextInt(tipos.length)];
            Falla falla = guardar(Falla.builder().cisterna(cisterna).tecnico(tecnicos.get(azar.nextInt(tecnicos.size())))
                .descripcion(tipo[0] + " · " + MARCA).fechaHora(reporte).estado(EstadoFalla.RESUELTA).build());
            double costo = Double.parseDouble(tipo[2]) * (0.75 + 0.5 * azar.nextDouble());
            guardar(HistorialMantenimiento.builder().falla(falla)
                .fecha(reporte.plusMinutes((long) (60 * Math.min(120, logNormal(9, 0.8, azar)))))
                .descripcion(tipo[1]).resultado("Reparación completada").observaciones(MARCA)
                .costo(BigDecimal.valueOf(costo).setScale(2, RoundingMode.HALF_UP)).build());
        }
        return total;
    }

    /** Personal activo de un rol (el SUPERADMIN, que tiene perfiles ocultos, queda fuera). */
    private <T> List<T> personal(String entidad, Class<T> tipo, RolesEnum rol) {
        return entityManager.createQuery("select x from " + entidad + " x join x.trabajador t where t.usuario.rol = :rol"
            + " and t.estado = :estado order by x.idTrabajador", tipo)
            .setParameter("rol", rol).setParameter("estado", Estado.ACTIVO).getResultList();
    }

    /** Horario de reparto: de 07:00 a 17:59 y sin domingos. */
    private static LocalDateTime enHorario(LocalDateTime t) {
        if (t.getHour() >= 18) t = t.toLocalDate().plusDays(1).atTime(7, t.getMinute());
        else if (t.getHour() < 7) t = t.toLocalDate().atTime(7, t.getMinute());
        return t.getDayOfWeek() == DayOfWeek.SUNDAY ? t.plusDays(1) : t;
    }

    private <T> T libre(List<T> recursos, Function<T, String> clave, LocalDateTime desde, LocalDateTime hasta, Random azar) {
        int inicio = azar.nextInt(recursos.size());
        for (int i = 0; i < recursos.size(); i++) {
            T recurso = recursos.get((inicio + i) % recursos.size());
            boolean cruza = ocupado.getOrDefault(clave.apply(recurso), List.of()).stream()
                .anyMatch(x -> x[0].isBefore(hasta) && x[1].isAfter(desde));
            if (!cruza) return recurso;
        }
        return null;
    }

    private void ocupar(Conductor conductor, Cisterna cisterna, LocalDateTime desde, LocalDateTime hasta) {
        LocalDateTime[] intervalo = { desde, hasta };
        ocupado.computeIfAbsent("C" + conductor.getIdTrabajador(), k -> new ArrayList<>()).add(intervalo);
        ocupado.computeIfAbsent("T" + cisterna.getIdCisterna(), k -> new ArrayList<>()).add(intervalo);
    }

    private void seguimiento(Pedido pedido, EstadoPedido estado, LocalDateTime fecha) {
        guardar(SeguimientoPedido.builder().pedido(pedido).estado(estado).fechaHora(fecha).observacion(MARCA).build());
    }

    private <T> T guardar(T entidad) {
        entityManager.persist(entidad);
        return entidad;
    }

    private static int elegirHora(Random azar) {
        double total = 0;
        for (double peso : PESO_HORA) total += peso;
        double r = azar.nextDouble() * total;
        for (int i = 0; i < HORAS.length; i++) {
            r -= PESO_HORA[i];
            if (r <= 0) return HORAS[i];
        }
        return HORAS[HORAS.length - 1];
    }

    /** Número aleatorio de eventos con media λ (algoritmo de Knuth). */
    private static int poisson(double lambda, Random azar) {
        double limite = Math.exp(-lambda);
        double producto = azar.nextDouble();
        int k = 0;
        while (producto > limite) {
            k++;
            producto *= azar.nextDouble();
        }
        return k;
    }

    /** Duración positiva con mediana dada y cola larga a la derecha (realista para tiempos de proceso). */
    private static double logNormal(double mediana, double dispersion, Random azar) {
        return mediana * Math.exp(dispersion * azar.nextGaussian());
    }
}
