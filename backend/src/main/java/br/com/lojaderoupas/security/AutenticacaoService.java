package br.com.lojaderoupas.security;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.ApiException;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AutenticacaoService {

    private final UsuarioRepository usuarios;
    private final PasswordEncoder codificador;
    private final LimitadorDeLogin limitador;
    private final AuditoriaService auditoria;
    private final Agora agora;
    private final String hashFicticio;

    AutenticacaoService(UsuarioRepository usuarios, PasswordEncoder codificador, LimitadorDeLogin limitador, AuditoriaService auditoria, Agora agora) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.limitador = limitador;
        this.auditoria = auditoria;
        this.agora = agora;
        this.hashFicticio = codificador.encode("comparacao-de-tempo-constante");
    }

    static String normalizarEmail(String email) { return email.strip().toLowerCase(Locale.ROOT); }

    static void validarTamanho(String senha) {
        if (senha.getBytes(StandardCharsets.UTF_8).length > 72) throw ApiException.regra("SENHA_LONGA", "A senha é longa demais.");
    }

    /** Sem transação envolvendo o BCrypt: não retém conexão do banco durante o cálculo do hash. */
    public UsuarioAutenticado autenticar(String emailInformado, String senha, String origem) {
        String email = normalizarEmail(emailInformado);
        exigirTentativa(origem, email);
        Usuario u = usuarios.findByEmail(email).orElse(null);
        // Compara sempre um hash para não revelar, pelo tempo de resposta, se o e-mail existe.
        boolean confere = codificador.matches(senha, u != null ? u.getSenhaHash() : hashFicticio);
        // A atualização condicional recusa o login se a senha foi trocada durante a verificação.
        if (u == null || !u.isAtivo() || !confere || usuarios.registrarLogin(u.getId(), agora.dataHora(), u.getSenhaHash()) == 0) {
            auditoria.registrarComo(null, "LOGIN_RECUSADO", "USUARIO", u == null ? null : u.getId(), null);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "CREDENCIAIS_INVALIDAS", "E-mail ou senha incorretos.");
        }
        limitador.teveSucesso(origem, email);
        auditoria.registrarComo(u.getId(), "LOGIN", "USUARIO", u.getId(), null);
        return new UsuarioAutenticado(u.getId(), u.getEmail(), u.getNome());
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void alterarSenha(long usuarioId, String sessao, String atual, String nova) {
        exigirTentativa("sessao-" + sessao, "senha");
        Usuario u = usuarios.findById(usuarioId).orElseThrow();
        if (!codificador.matches(atual, u.getSenhaHash())) {
            auditoria.registrar("SENHA_RECUSADA", "USUARIO", usuarioId, null);
            throw ApiException.regra("SENHA_INCORRETA", "A senha atual está incorreta.");
        }
        if (atual.equals(nova)) throw ApiException.regra("SENHA_REPETIDA", "A nova senha deve ser diferente da atual.");
        validarTamanho(nova);
        u.setSenhaHash(codificador.encode(nova));
        auditoria.registrar("SENHA_ALTERADA", "USUARIO", u.getId(), null);
    }

    private void exigirTentativa(String origem, String email) {
        if (limitador.permitir(origem, email)) return;
        auditoria.registrarComo(null, "TENTATIVAS_BLOQUEADAS", "USUARIO", null, null);
        throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "MUITAS_TENTATIVAS", "Muitas tentativas. Aguarde 15 minutos e tente novamente.");
    }
}
