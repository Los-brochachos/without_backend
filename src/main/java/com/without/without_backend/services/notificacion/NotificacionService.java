package com.without.without_backend.services.notificacion;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.without.without_backend.dto.notificacion.NotificacionResponse;
import com.without.without_backend.entities.notificacion.Notificacion;
import com.without.without_backend.entities.usuario.Usuario;
import com.without.without_backend.repositories.notificacion.NotificacionRepository;
import com.without.without_backend.repositories.usuario.UsuarioRepository;
import com.without.without_backend.utils.Estado;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class NotificacionService {

    static final int LIMITE = 30;
    static final int DIAS_CONSERVADAS = 90;
    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    private final NotificacionRepository repository;
    private final UsuarioRepository usuarios;

    /** Una por destinatario activo, sin avisar a quien realizó la acción. Transacción propia (se llama tras el commit). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void guardar(EventoNotificacion e, String correoActor) {
        LocalDateTime ahora = LocalDateTime.now(LIMA);
        // ":roles in ()" no es válido: se consulta cada grupo solo si tiene elementos.
        List<Usuario> porId = e.usuarios().isEmpty() ? List.of() : usuarios.findAllById(e.usuarios());
        List<Usuario> porRol = e.roles().isEmpty() ? List.of() : usuarios.findByRolIn(e.roles());
        List<Notificacion> nuevas = java.util.stream.Stream.concat(porId.stream(), porRol.stream()).distinct()
            .filter(u -> u.getEstado() == Estado.ACTIVO && !u.getCorreo().equals(correoActor))
            .map(u -> Notificacion.builder().usuario(u).tipo(e.tipo()).titulo(recortar(e.titulo(), 120))
                .mensaje(recortar(e.mensaje(), 300)).ruta(e.ruta()).fecha(ahora).build())
            .toList();
        repository.saveAll(nuevas);
        repository.borrarAnteriores(ahora.minusDays(DIAS_CONSERVADAS));
    }

    @Transactional(readOnly = true)
    public List<NotificacionResponse> listar(String correo) {
        return repository.findByUsuarioCorreoOrderByIdNotificacionDesc(correo, PageRequest.of(0, LIMITE)).stream()
            .map(n -> new NotificacionResponse(n.getIdNotificacion(), n.getTipo(), n.getTitulo(), n.getMensaje(), n.getRuta(), n.isLeida(), n.getFecha()))
            .toList();
    }

    @Transactional(readOnly = true)
    public long pendientes(String correo) {
        return repository.countByUsuarioCorreoAndLeidaFalse(correo);
    }

    /** 404 si no existe o es de otra persona. */
    @Transactional
    public void marcarLeida(Integer id, String correo) {
        repository.findByIdNotificacionAndUsuarioCorreo(id, correo)
            .orElseThrow(() -> new NoSuchElementException("Notificación no encontrada")).setLeida(true);
    }

    @Transactional
    public void marcarTodas(String correo) {
        repository.marcarTodas(correo);
    }

    @Transactional
    public void borrarLeidas(String correo) {
        repository.borrarLeidas(correo);
    }

    private static String recortar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max - 1) + "…";
    }
}
