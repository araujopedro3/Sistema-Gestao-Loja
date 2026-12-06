package br.com.lojaderoupas.shared.auditoria;

import br.com.lojaderoupas.security.UsuarioAtual;
import br.com.lojaderoupas.shared.Agora;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Trilha de auditoria (somente inserção). Nunca gravar senhas ou dados pessoais em "detalhes". */
@Service
public class AuditoriaService {

    private final JdbcClient jdbc;
    private final Agora agora;
    private final UsuarioAtual usuario;

    AuditoriaService(JdbcClient jdbc, Agora agora, UsuarioAtual usuario) {
        this.jdbc = jdbc;
        this.agora = agora;
        this.usuario = usuario;
    }

    public void registrar(String acao, String entidade, Long entidadeId, String detalhes) {
        registrarComo(usuario.idOuNulo(), acao, entidade, entidadeId, detalhes);
    }

    public void registrarComo(Long usuarioId, String acao, String entidade, Long entidadeId, String detalhes) {
        String texto = detalhes != null && detalhes.length() > 1000 ? detalhes.substring(0, 1000) : detalhes;
        jdbc.sql("INSERT INTO auditoria (data_hora, usuario_id, acao, entidade, entidade_id, detalhes, ip) VALUES (?, ?, ?, ?, ?, ?, ?)")
            .params(agora.dataHora(), usuarioId, acao, entidade, entidadeId, texto, ip()).update();
    }

    private static String ip() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a ? a.getRequest().getRemoteAddr() : null;
    }
}
