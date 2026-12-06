package br.com.lojaderoupas.financeiro;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AlocacaoRepository extends JpaRepository<AlocacaoRecebimento, Long> {
    /** Partes do recebimento que ainda não foram devolvidas. */
    @Query("""
        select a from AlocacaoRecebimento a where a.recebimentoId = :recebimentoId and a.estornaAlocacaoId is null
          and not exists (select 1 from AlocacaoRecebimento e where e.estornaAlocacaoId = a.id) order by a.id""")
    List<AlocacaoRecebimento> pendentesDoRecebimento(long recebimentoId);

    /** Partes recebidas desta dívida que ainda não foram devolvidas. */
    @Query("""
        select a from AlocacaoRecebimento a where a.contaReceberId = :contaId and a.estornaAlocacaoId is null
          and not exists (select 1 from AlocacaoRecebimento e where e.estornaAlocacaoId = a.id) order by a.id""")
    List<AlocacaoRecebimento> pendentesDaConta(long contaId);
}
