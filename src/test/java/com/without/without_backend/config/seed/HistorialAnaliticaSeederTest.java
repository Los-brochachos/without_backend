package com.without.without_backend.config.seed;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import com.without.without_backend.entities.atencion.Atencion;
import com.without.without_backend.entities.cisterna.Falla;
import com.without.without_backend.repositories.pedido.PedidoRepository;
import com.without.without_backend.services.analitica.AnaliticaService;
import com.without.without_backend.services.analitica.TableroService;
import com.without.without_backend.support.TestDatabaseInitializer;
import com.without.without_backend.utils.atencion.EstadoAtencion;
import com.without.without_backend.utils.pedido.EstadoPedido;

import jakarta.persistence.EntityManager;

/** Genera el historial sobre MySQL de pruebas (se revierte al terminar) y comprueba sus reglas y la analítica. */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseInitializer.class)
@Transactional
class HistorialAnaliticaSeederTest {
    @Autowired private AutowireCapableBeanFactory fabrica;
    @Autowired private EntityManager em;
    @Autowired private TableroService tablero;
    @Autowired private AnaliticaService analitica;
    @Autowired private PedidoRepository pedidos;

    private long contar(String jpql) {
        return em.createQuery("select count(x) from " + jpql, Long.class).getSingleResult();
    }

    @Test
    @DisplayName("Genera datos cerrados y sin cruces, no se repite y alimenta las tres analíticas")
    void generaHistorialValido() throws Exception {
        fabrica.createBean(DatabaseSeeder.class).run();
        em.flush();
        long atencionesBase = contar("Atencion x");
        HistorialAnaliticaSeeder seeder = fabrica.createBean(HistorialAnaliticaSeeder.class);

        seeder.run();
        assertEquals(atencionesBase, contar("Atencion x"), "Apagado (valor por defecto) no debe escribir nada");

        ReflectionTestUtils.setField(seeder, "activo", true);
        seeder.run();
        em.flush();
        long total = contar("Pedido x");
        String marca = HistorialAnaliticaSeeder.MARCA;
        List<Atencion> nuevas = em.createQuery("select a from Atencion a where a.observaciones = :m", Atencion.class).setParameter("m", marca).getResultList();
        List<Falla> fallas = em.createQuery("select f from Falla f where f.descripcion like :m", Falla.class).setParameter("m", "%" + marca).getResultList();
        System.out.println("HISTORIAL pedidos=" + total + " atenciones=" + nuevas.size() + " fallas=" + fallas.size());
        assertTrue(total > 200 && nuevas.size() > 150);
        assertEquals(50, fallas.size());
        assertTrue(fallas.stream().map(f -> f.getCisterna().getIdCisterna()).distinct().count() > 2, "Fallas en varias cisternas");

        LocalDateTime ahora = LocalDateTime.now();
        for (Atencion a : nuevas) {
            assertTrue(a.getEstado() == EstadoAtencion.FINALIZADA || a.getEstado() == EstadoAtencion.CANCELADA);
            assertTrue(a.getFechaFinProgramada().isBefore(ahora), "Solo atenciones pasadas");
            if (a.getEstado() == EstadoAtencion.FINALIZADA) {
                assertTrue(a.getFechaFin().isAfter(a.getFechaInicio()) && !a.getFechaInicio().isBefore(a.getFechaInicioProgramada()));
            }
        }
        assertEquals(0, contar("SeguimientoPedido x where x.observacion like 'Hist%' and x.fechaHora > current_timestamp"));
        List<Atencion> fin = nuevas.stream().filter(a -> a.getEstado() == EstadoAtencion.FINALIZADA).toList();
        for (int i = 0; i < fin.size(); i++) for (int j = i + 1; j < fin.size(); j++) {
            Atencion a = fin.get(i), b = fin.get(j);
            if (!a.getConductor().equals(b.getConductor()) && !a.getCisterna().equals(b.getCisterna())) continue;
            assertFalse(a.getFechaInicio().isBefore(b.getFechaFin()) && b.getFechaInicio().isBefore(a.getFechaFin()), "Cruce de conductor o cisterna");
        }

        seeder.run();
        em.flush();
        assertEquals(total, contar("Pedido x"), "La segunda ejecución no repite datos");

        em.clear();
        LocalDate hoy = LocalDate.now();
        var at = tablero.atenciones(hoy.minusDays(364), hoy);
        var fa = tablero.fallas(hoy.minusDays(364), hoy);
        var pe = analitica.pedidos(hoy.minusDays(364), hoy);
        System.out.println("ATENCIONES " + at.indicadores() + "\nFALLAS " + fa.indicadores());
        assertTrue(at.indicadores().get(1).actual() > 50 && at.indicadores().get(1).actual() < 95, "Puntualidad variada");
        assertNotNull(fa.indicadores().get(3).actual());
        assertFalse(pe.tendencia().isEmpty());
        assertTrue(pedidos.buscarPaginado(null, EstadoPedido.ENTREGADO, "%clinica%", PageRequest.of(0, 5)).getTotalElements() > 0);
        assertTrue(pedidos.buscarPaginado(null, null, "%alta%", PageRequest.of(0, 5)).getTotalElements() > 0);
    }
}
