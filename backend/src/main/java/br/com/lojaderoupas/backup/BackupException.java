package br.com.lojaderoupas.backup;

/** Falha de uma etapa do backup ou da restauração. A mensagem nunca contém segredos. */
public class BackupException extends RuntimeException {
    public BackupException(String mensagem) { super(mensagem); }
    public BackupException(String mensagem, Throwable causa) { super(mensagem, causa); }
}
