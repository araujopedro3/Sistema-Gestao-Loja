package br.com.lojaderoupas.financeiro;

import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface LancamentoRepository extends JpaRepository<LancamentoCaderneta, Long> {

    @Query(value = "SELECT saldo_apos FROM lancamento_caderneta WHERE cliente_id = ?1 ORDER BY id DESC LIMIT 1", nativeQuery = true)
    Optional<BigDecimal> ultimoSaldo(long clienteId);
}
