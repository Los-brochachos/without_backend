package com.without.without_backend.utils;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.BiFunction;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.annotation.Transactional;

import com.without.without_backend.config.seed.DatabaseSeeder;
import com.without.without_backend.config.seed.SuperAdminInicializador;
import com.without.without_backend.dto.comun.PaginaResponse;
import com.without.without_backend.services.atencion.AtencionService;
import com.without.without_backend.services.cisterna.CisternaService;
import com.without.without_backend.services.cisterna.FallaService;
import com.without.without_backend.services.cisterna.HistorialMantenimientoService;
import com.without.without_backend.services.cliente.ClienteService;
import com.without.without_backend.services.pedido.ProductoService;
import com.without.without_backend.services.trabajador.ConductorService;
import com.without.without_backend.services.trabajador.TrabajadorService;
import com.without.without_backend.services.usuario.UsuarioService;
import com.without.without_backend.support.TestDatabaseInitializer;

import jakarta.persistence.EntityManager;

/** Sobre MySQL de pruebas (se revierte): la paginación en la base da lo mismo que el listado completo de cada módulo. */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseInitializer.class)
@Transactional
class PaginacionBaseDatosTest {
    @Autowired private AutowireCapableBeanFactory fabrica;
    @Autowired private EntityManager em;
    @Autowired private ClienteService clientes;
    @Autowired private UsuarioService usuarios;
    @Autowired private TrabajadorService trabajadores;
    @Autowired private ConductorService conductores;
    @Autowired private ProductoService productos;
    @Autowired private CisternaService cisternas;
    @Autowired private AtencionService atenciones;
    @Autowired private FallaService fallas;
    @Autowired private HistorialMantenimientoService historial;

    private <T> void igual(java.util.function.Supplier<List<T>> listar, BiFunction<Integer, Integer, PaginaResponse<T>> paginar, boolean mismoOrden) {
        em.flush();
        em.clear();
        List<T> completo = listar.get();
        em.clear();
        List<T> unido = new ArrayList<>();
        PaginaResponse<T> p;
        int n = 0;
        do {
            p = paginar.apply(n++, 3);
            assertEquals(completo.size(), p.totalElementos());
            assertTrue(p.contenido().size() <= 3);
            unido.addAll(p.contenido());
        } while (!p.ultima());
        if (mismoOrden) assertEquals(completo, unido);
        else assertEquals(new HashSet<>(completo), new HashSet<>(unido));
        assertEquals(completo.size(), new HashSet<>(unido).size(), "Sin filas repetidas entre páginas");
    }

    @Test
    @DisplayName("Los 9 listados paginados coinciden con el completo, con búsqueda, filtros y superadmin oculto")
    void coincideConElListadoCompleto() throws Exception {
        fabrica.createBean(DatabaseSeeder.class).run();
        fabrica.createBean(SuperAdminInicializador.class).run();

        igual(clientes::listarClientesTodos, (p, t) -> clientes.listarPaginado(p, t, null, null), true);
        igual(usuarios::findAll, (p, t) -> usuarios.listarPaginado(p, t, "", "TODOS", null), true);
        igual(trabajadores::listarTodos, (p, t) -> trabajadores.listarPaginado(p, t, null, null, null), false);
        igual(conductores::listarActivos, (p, t) -> conductores.listarActivosPaginado(p, t, null), true);
        igual(productos::listarTodos, (p, t) -> productos.listarPaginado(false, p, t, null, null), true);
        igual(cisternas::listar, (p, t) -> cisternas.listarPaginado(false, p, t, null, null), true);
        igual(cisternas::listarActivas, (p, t) -> cisternas.listarPaginado(true, p, t, null, null), true);
        igual(atenciones::listar, (p, t) -> atenciones.listarPaginado(p, t, null, null), true);
        igual(fallas::listar, (p, t) -> fallas.listarPaginado(p, t, null, null), true);
        igual(historial::listar, (p, t) -> historial.listarPaginado(p, t, null), true);

        // Sin tildes ni mayúsculas, nombre y apellido juntos, números y enums.
        assertEquals(1, clientes.listarPaginado(0, 10, "CLÍNICA demo", null).totalElementos());
        assertEquals(1, conductores.listarActivosPaginado(0, 10, "maria quispe").totalElementos());
        assertTrue(conductores.listarActivosPaginado(0, 10, "a_iiic").totalElementos() > 0);
        assertEquals(1, productos.listarPaginado(false, 0, 10, "oxígeno medicinal", "ACTIVO").totalElementos());
        assertEquals(0, productos.listarPaginado(false, 0, 10, "%", null).totalElementos(), "% se busca literalmente");
        String dni = trabajadores.listarTodos().get(0).dni();
        assertEquals(1, trabajadores.listarPaginado(0, 10, dni, "activo", null).totalElementos());
        assertTrue(trabajadores.listarPaginado(0, 50, null, null, "TECNICO").contenido().stream().allMatch(x -> x.rol() == RolesEnum.TECNICO));
        assertEquals(0, trabajadores.listarPaginado(0, 10, "Super Administrador", null, null).totalElementos());
        assertEquals(0, atenciones.listarPaginado(0, 10, null, "INVENTADO").totalElementos());
        var una = atenciones.listar().get(0);
        assertTrue(atenciones.listarPaginado(0, 50, una.nombreConductor(), una.estado().name()).contenido().contains(una));
        assertTrue(atenciones.listarPaginado(5000, 10, null, null).contenido().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> fallas.listarPaginado(-1, 10, null, null));
        assertThrows(IllegalArgumentException.class, () -> fallas.listarPaginado(0, 51, null, null));
    }

    @Test
    @DisplayName("Solo carga las filas de la página (no toda la tabla) y en pocas consultas")
    void cargaSoloLaPagina() throws Exception {
        fabrica.createBean(DatabaseSeeder.class).run();
        em.flush();
        em.clear();
        Statistics s = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        s.setStatisticsEnabled(true);
        s.clear();
        assertEquals(2, atenciones.listarPaginado(0, 2, null, null).contenido().size());
        assertTrue(s.getEntityStatistics("com.without.without_backend.entities.atencion.Atencion").getLoadCount() <= 2);
        System.out.println("CONSULTAS atenciones=" + s.getPrepareStatementCount());
        assertTrue(s.getPrepareStatementCount() <= 12, "Consultas: " + s.getPrepareStatementCount());
        s.setStatisticsEnabled(false);
    }
}
