package br.com.lojaderoupas.financeiro;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface RecebimentoRepository extends JpaRepository<Recebimento, Long> {
    List<Recebimento> findByVendaIdAndNaturezaOrderById(long vendaId, String natureza);
}
