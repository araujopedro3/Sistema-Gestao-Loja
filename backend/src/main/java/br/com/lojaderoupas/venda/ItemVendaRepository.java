package br.com.lojaderoupas.venda;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface ItemVendaRepository extends JpaRepository<ItemVenda, Long> {
    List<ItemVenda> findByVendaIdOrderById(long vendaId);
}
