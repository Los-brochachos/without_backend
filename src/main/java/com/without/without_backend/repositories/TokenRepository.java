package com.without.without_backend.repositories;
/*esto es una prueba de maria! */
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.without.without_backend.entities.usuario.Token;
import com.without.without_backend.entities.usuario.Usuario;

public interface TokenRepository extends JpaRepository<Token,Long> {

    /**
     * Busca el refresh token (guardado como hash) y BLOQUEA la fila hasta terminar la transacción,
     * para que el mismo refresh no se consuma dos veces a la vez (refresh-token y logout).
     * Consulta nativa con FOR UPDATE simple: con @Lock(PESSIMISTIC_WRITE) Hibernate genera
     * "FOR UPDATE OF <alias>", que MySQL acepta pero TiDB (producción) rechaza, y fallaban el logout
     * y la renovación de sesión. Mismo arreglo que ConductorRepository.
     */
    @Query(value = "SELECT * FROM token WHERE token = :token FOR UPDATE", nativeQuery = true)
    Optional<Token> findByToken(@Param("token") String token);

    Optional<List<Token>> findByUser(Usuario usuario);

}
