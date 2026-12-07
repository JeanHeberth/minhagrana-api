package com.br.minhagranaapi.usuario.repository;

import com.br.minhagranaapi.usuario.domain.Usuario;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface UsuarioRepository extends MongoRepository<Usuario, String> {

    /** O e-mail chega já normalizado em minúsculas (RN01). */
    boolean existsByEmail(String email);
}
