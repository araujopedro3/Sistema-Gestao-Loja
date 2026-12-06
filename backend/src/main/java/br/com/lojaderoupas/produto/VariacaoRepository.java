package br.com.lojaderoupas.produto;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface VariacaoRepository extends JpaRepository<VariacaoProduto, Long> {

    /** Bloqueia as linhas sempre em ordem de id, evitando deadlock entre vendas com itens em ordens diferentes. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VariacaoProduto v where v.id in :ids order by v.id")
    List<VariacaoProduto> bloquear(Collection<Long> ids);

    List<VariacaoProduto> findByProdutoIdOrderById(long produtoId);

    boolean existsBySku(String sku);

    boolean existsBySkuAndIdNot(String sku, long id);
}
