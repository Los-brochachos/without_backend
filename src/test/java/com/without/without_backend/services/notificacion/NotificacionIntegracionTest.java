package com.without.without_backend.services.notificacion;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.without.without_backend.entities.cliente.Cliente;
import com.without.without_backend.entities.pedido.Pedido;
import com.without.without_backend.entities.usuario.Usuario;
import com.without.without_backend.repositories.notificacion.NotificacionRepository;
import com.without.without_backend.repositories.usuario.UsuarioRepository;
import com.without.without_backend.support.TestDatabaseInitializer;
import com.without.without_backend.utils.Estado;
import com.without.without_backend.utils.RolesEnum;
import com.without.without_backend.utils.pedido.EstadoPedido;

/** Sobre MySQL de pruebas, con transacciones reales; limpia lo que crea. */
@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseInitializer.class)
class NotificacionIntegracionTest {
    @Autowired private ApplicationEventPublisher eventos;
    @Autowired private PlatformTransactionManager tm;
    @Autowired private NotificacionService service;
    @Autowired private NotificacionRepository notificaciones;
    @Autowired private UsuarioRepository usuarios;
    private List<Usuario> creados;

    @BeforeEach
    void preparar() {
        creados = usuarios.saveAll(List.of(usuario("prog", RolesEnum.PROGRAMADOR, Estado.ACTIVO), usuario("prog2", RolesEnum.PROGRAMADOR, Estado.INACTIVO),
            usuario("admin", RolesEnum.ADMIN, Estado.ACTIVO), usuario("super", RolesEnum.SUPERADMIN, Estado.ACTIVO), usuario("cli", RolesEnum.CLIENTE, Estado.ACTIVO)));
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
        notificaciones.deleteAll();
        usuarios.deleteAll(creados);
    }

    private static Usuario usuario(String cuenta, RolesEnum rol, Estado estado) {
        return Usuario.builder().correo(cuenta + "@noti.test").contraseña("x").rol(rol).estado(estado).build();
    }

    private long de(String cuenta) {
        return service.pendientes(cuenta + "@noti.test");
    }

    private Pedido pedido() {
        return Pedido.builder().idPedido(7).cliente(Cliente.builder().razonSocial("Clínica").usuario(creados.get(4)).build()).build();
    }

    @Test
    @DisplayName("Tras confirmar avisa a los activos del rol (y al SUPERADMIN con el ADMIN), menos a quien hizo la acción")
    void destinatarios() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("admin@noti.test", null));
        new TransactionTemplate(tm).executeWithoutResult(s -> {
            eventos.publishEvent(Notificar.pedidoNuevo(pedido()));
            eventos.publishEvent(Notificar.pedidoCambioEstado(pedido(), EstadoPedido.DESPACHADO));
            assertEquals(0, notificaciones.count(), "Nada se guarda antes de confirmar");
        });
        assertEquals(1, de("prog"));
        assertEquals(0, de("prog2"));
        assertEquals(0, de("admin"));
        assertEquals(1, de("super"));
        assertEquals(1, de("cli"));
        assertEquals("/cliente/pedidos/7", service.listar("cli@noti.test").get(0).ruta());
    }

    @Test
    @DisplayName("Si la operación se deshace no hay notificación")
    void rollback() {
        new TransactionTemplate(tm).executeWithoutResult(s -> {
            eventos.publishEvent(Notificar.pedidoNuevo(pedido()));
            s.setRollbackOnly();
        });
        assertEquals(0, notificaciones.count());
    }

    @Test
    @DisplayName("Cada usuario lee, marca y borra solo las suyas")
    void propias() {
        new TransactionTemplate(tm).executeWithoutResult(s -> eventos.publishEvent(Notificar.pedidoNuevo(pedido())));
        Integer id = service.listar("prog@noti.test").get(0).idNotificacion();
        assertThrows(NoSuchElementException.class, () -> service.marcarLeida(id, "cli@noti.test"));
        service.marcarLeida(id, "prog@noti.test");
        assertEquals(0, de("prog"));
        assertEquals(1, de("admin"));
        service.borrarLeidas("prog@noti.test");
        assertTrue(service.listar("prog@noti.test").isEmpty());
        service.marcarTodas("admin@noti.test");
        assertEquals(0, de("admin"));
        assertEquals(1, de("super"));
    }
}
