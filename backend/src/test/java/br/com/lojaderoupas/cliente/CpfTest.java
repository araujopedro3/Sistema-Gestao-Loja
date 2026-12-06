package br.com.lojaderoupas.cliente;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CpfTest {

    @ParameterizedTest
    @CsvSource({"52998224725,true", "11144477735,true", "52998224724,false", "00000000000,false", "123,false", "529982247250,false"})
    void confereDigitos(String cpf, boolean valido) {
        assertThat(Cpf.valido(cpf)).isEqualTo(valido);
    }
}
