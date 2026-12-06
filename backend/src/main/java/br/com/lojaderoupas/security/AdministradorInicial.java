package br.com.lojaderoupas.security;

import br.com.lojaderoupas.shared.Agora;
import br.com.lojaderoupas.shared.Texto;
import br.com.lojaderoupas.shared.auditoria.AuditoriaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Cria o único administrador a partir de ADMIN_EMAIL/ADMIN_SENHA quando ainda não há usuários. */
@Component
class AdministradorInicial implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdministradorInicial.class);

    private final UsuarioRepository usuarios;
    private final PasswordEncoder codificador;
    private final Agora agora;
    private final AuditoriaService auditoria;
    private final String nome;
    private final String email;
    private final String senha;

    AdministradorInicial(UsuarioRepository usuarios, PasswordEncoder codificador, Agora agora, AuditoriaService auditoria, @Value("${app.admin.nome}") String nome,
                         @Value("${app.admin.email}") String email, @Value("${app.admin.senha}") String senha) {
        this.usuarios = usuarios;
        this.codificador = codificador;
        this.agora = agora;
        this.auditoria = auditoria;
        this.nome = nome;
        this.email = email;
        this.senha = senha;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (usuarios.count() > 0) return;
        if (Texto.limpar(email) == null || Texto.limpar(senha) == null) {
            log.warn("Nenhum usuário cadastrado. Defina ADMIN_EMAIL e ADMIN_SENHA e reinicie para criar o administrador.");
            return;
        }
        if (senha.length() < 10) throw new IllegalStateException("ADMIN_SENHA deve ter ao menos 10 caracteres.");
        AutenticacaoService.validarTamanho(senha);
        var u = usuarios.save(new Usuario(nome, AutenticacaoService.normalizarEmail(email), codificador.encode(senha), agora.dataHora()));
        auditoria.registrarComo(u.getId(), "ADMINISTRADOR_CRIADO", "USUARIO", u.getId(), null);
        log.info("Administrador inicial criado. Remova ADMIN_SENHA do ambiente.");
    }
}
