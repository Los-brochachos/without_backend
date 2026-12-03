package com.without.without_backend.repositories.usuario;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.without.without_backend.entities.usuario.Usuario;
import com.without.without_backend.utils.RolesEnum;

public interface UsuarioRepository extends JpaRepository<Usuario,Integer>, com.without.without_backend.repositories.ListadoPaginable<Usuario>{
    Optional<Usuario> findByCorreo(String correo);

    /** Para garantizar que exista un solo SUPERADMIN. */
    boolean existsByRol(RolesEnum rol);

    java.util.List<Usuario> findByRolIn(java.util.Collection<com.without.without_backend.utils.RolesEnum> roles);

    /** Listado paginado: carga las relaciones en la misma consulta. */
    @Override
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"cliente", "trabajador"})
    org.springframework.data.domain.Page<Usuario> findAll(org.springframework.data.jpa.domain.Specification<Usuario> filtro, org.springframework.data.domain.Pageable pagina);
}
