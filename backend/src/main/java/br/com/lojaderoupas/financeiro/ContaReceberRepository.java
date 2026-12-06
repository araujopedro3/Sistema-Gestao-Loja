package br.com.lojaderoupas.financeiro;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ContaReceberRepository extends JpaRepository<ContaReceber, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ContaReceber c where c.clienteId = :clienteId and c.status = 'ABERTA' order by c.id")
    List<ContaReceber> bloquearAbertas(long clienteId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ContaReceber c where c.id in :ids order by c.id")
    List<ContaReceber> bloquear(Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ContaReceber c where c.vendaId = :vendaId order by c.id")
    List<ContaReceber> bloquearPorVenda(long vendaId);
}
