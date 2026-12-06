package br.com.lojaderoupas.estoque;

import org.springframework.data.jpa.repository.JpaRepository;

interface MovimentacaoRepository extends JpaRepository<MovimentacaoEstoque, Long> {}
