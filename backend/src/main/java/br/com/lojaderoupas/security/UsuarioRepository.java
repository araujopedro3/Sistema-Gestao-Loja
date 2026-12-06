package br.com.lojaderoupas.security;

import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByEmail(String email);

    @Transactional
    @Modifying
    @Query("update Usuario u set u.ultimoLoginEm = :quando where u.id = :id and u.senhaHash = :hash and u.ativo = true")
    int registrarLogin(Long id, LocalDateTime quando, String hash);
}
