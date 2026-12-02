package com.without.without_backend.repositories.imagen;

import org.springframework.data.jpa.repository.JpaRepository;

import com.without.without_backend.entities.imagen.Imagen;

public interface ImagenRepository extends JpaRepository<Imagen, String> {
}
