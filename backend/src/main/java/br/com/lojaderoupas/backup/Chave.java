package br.com.lojaderoupas.backup;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/**
 * Chave AES-256 dos backups. Fica FORA dos backups e deve ter uma cópia protegida em outro lugar:
 * sem ela, nenhum backup pode ser lido.
 */
public final class Chave {

    static final String PREFIXO = "LOJA-BACKUP-CHAVE-v1:";

    private final byte[] bytes;
    private final byte[] identificador;

    private Chave(byte[] bytes) {
        if (bytes.length != 32) throw new BackupException("Chave de backup inválida: tamanho incorreto.");
        this.bytes = bytes.clone();
        try {
            this.identificador = Arrays.copyOf(MessageDigest.getInstance("SHA-256").digest(bytes), 8);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Chave gerar() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return new Chave(b);
    }

    public static Chave ler(Path arquivo) {
        try {
            String texto = Files.readString(arquivo, StandardCharsets.US_ASCII).strip();
            return deTexto(texto);
        } catch (IOException e) {
            throw new BackupException("Não foi possível ler o arquivo da chave de backup (" + arquivo + ").", e);
        }
    }

    /** Aceita o texto completo da chave (por exemplo, digitado a partir da cópia impressa). */
    public static Chave deTexto(String texto) {
        String t = texto.replaceAll("\\s", "");
        if (!t.startsWith(PREFIXO)) throw new BackupException("O conteúdo informado não é uma chave de backup deste sistema.");
        try {
            return new Chave(Base64.getDecoder().decode(t.substring(PREFIXO.length())));
        } catch (IllegalArgumentException e) {
            throw new BackupException("Chave de backup corrompida (texto incompleto ou alterado).");
        }
    }

    /** Grava somente se o arquivo ainda não existir: uma chave nunca é substituída sem querer. */
    public void salvar(Path arquivo) {
        try {
            if (arquivo.getParent() != null) Files.createDirectories(arquivo.getParent());
            Files.writeString(arquivo, texto() + System.lineSeparator(), StandardCharsets.US_ASCII, StandardOpenOption.CREATE_NEW);
            Permissoes.restringir(arquivo);
        } catch (FileAlreadyExistsException e) {
            throw new BackupException("Já existe uma chave em " + arquivo + ". Ela não será substituída.");
        } catch (IOException e) {
            throw new BackupException("Não foi possível gravar a chave em " + arquivo + ".", e);
        }
    }

    /** Texto completo da chave. Use apenas para criar a cópia de segurança; nunca registre em log. */
    public String texto() { return PREFIXO + Base64.getEncoder().encodeToString(bytes); }

    SecretKey chaveAes() { return new SecretKeySpec(bytes, "AES"); }

    byte[] identificadorBytes() { return identificador.clone(); }

    public String identificador() { return HexFormat.of().formatHex(identificador); }

    @Override
    public String toString() { return "Chave[" + identificador() + "]"; }
}
