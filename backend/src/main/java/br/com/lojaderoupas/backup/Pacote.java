package br.com.lojaderoupas.backup;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Pacote do backup (ZIP): banco.sql + manifesto.json com hashes para conferência na restauração. */
final class Pacote {

    record ArquivoInfo(String nome, long bytes, String sha256) {}

    record Manifesto(int formato, String sistema, String criadoEm, String fuso, String chave, String banco, String versaoServidor,
                     String versaoMysqldump, long bytesBanco, String sha256Banco, Map<String, Long> linhasAproximadas,
                     List<ArquivoInfo> arquivos) {}

    static final String BANCO = "banco.sql";
    static final String MANIFESTO = "manifesto.json";
    private static final ObjectMapper JSON = new ObjectMapper();

    private Pacote() {}

    static String sha256(Path arquivo) {
        try (InputStream in = Files.newInputStream(arquivo)) {
            return sha256(in);
        } catch (IOException e) {
            throw new BackupException("Não foi possível ler " + arquivo.getFileName() + ".", e);
        }
    }

    static String sha256(InputStream in) throws IOException {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            try (var d = new DigestInputStream(in, md)) {
                d.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static String md5(Path arquivo) {
        try (InputStream in = Files.newInputStream(arquivo)) {
            var md = MessageDigest.getInstance("MD5");
            try (var d = new DigestInputStream(in, md)) {
                d.transferTo(java.io.OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (IOException | NoSuchAlgorithmException e) {
            throw new BackupException("Não foi possível calcular o hash de " + arquivo.getFileName() + ".", e);
        }
    }

    static void criar(Path destino, Path dump, Manifesto manifesto) {
        try (var zip = new ZipOutputStream(Files.newOutputStream(destino))) {
            zip.setLevel(9);
            zip.putNextEntry(new ZipEntry(MANIFESTO));
            zip.write(JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(manifesto));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry(BANCO));
            Files.copy(dump, zip);
            zip.closeEntry();
        } catch (IOException e) {
            throw new BackupException("Falha ao compactar o backup.", e);
        }
    }

    /** Confere estrutura, hash e término da exportação. Devolve o manifesto. */
    static Manifesto verificar(Path pacote) {
        try (var zip = new ZipFile(pacote.toFile())) {
            var em = zip.getEntry(MANIFESTO);
            var eb = zip.getEntry(BANCO);
            if (em == null || eb == null) throw new BackupException("Pacote de backup incompleto.");
            Manifesto m;
            try (var in = zip.getInputStream(em)) {
                m = JSON.readValue(in, Manifesto.class);
            }
            if (m.formato() != 1) throw new BackupException("Formato de backup desconhecido: " + m.formato());
            String hash;
            try (var in = zip.getInputStream(eb)) {
                hash = sha256(in);
            }
            if (!hash.equals(m.sha256Banco())) throw new BackupException("O conteúdo do banco no pacote não confere com o manifesto.");
            if (eb.getSize() != m.bytesBanco()) throw new BackupException("Tamanho do banco no pacote não confere.");
            return m;
        } catch (IOException e) {
            throw new BackupException("Pacote de backup corrompido.", e);
        }
    }

    static void extrairBanco(Path pacote, Path destino) {
        try (var zip = new ZipFile(pacote.toFile()); var in = zip.getInputStream(zip.getEntry(BANCO))) {
            Files.copy(in, destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BackupException("Não foi possível extrair o banco do pacote.", e);
        }
    }
}
