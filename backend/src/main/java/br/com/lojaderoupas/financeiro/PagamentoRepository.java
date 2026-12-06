package br.com.lojaderoupas.financeiro;

import org.springframework.data.jpa.repository.JpaRepository;

interface PagamentoRepository extends JpaRepository<PagamentoRealizado, Long> {
    boolean existsByEstornoDeId(long id);
}
