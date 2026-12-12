package com.br.minhagranaapi.relatorio.domain;

import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Monta o CSV da exportação (HU-18): separador ";", UTF-8 com BOM, CRLF, data dd/MM/yyyy e valor com vírgula e
 * duas casas. Campos de texto que começam com = + - @ tab ou CR levam apóstrofo (injeção de fórmula).
 */
public final class CsvDeLancamentos {

    private static final String CABECALHO = "data;descricao;conta;categoria;tipo;valor;pago";
    private static final String FIM_DE_LINHA = "\r\n";
    private static final byte[] BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private CsvDeLancamentos() {
    }

    public static byte[] formatar(List<LinhaCsv> linhas) {
        var csv = new StringBuilder(CABECALHO).append(FIM_DE_LINHA);
        for (var linha : linhas) {
            csv.append(LocalDate.parse(linha.data()).format(DATA)).append(';')
                    .append(texto(linha.descricao())).append(';')
                    .append(texto(linha.conta())).append(';')
                    .append(texto(linha.categoria())).append(';')
                    .append(linha.tipo().name()).append(';')
                    .append(linha.valor().setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ','))
                    .append(';')
                    .append(linha.pago() ? "sim" : "não")
                    .append(FIM_DE_LINHA);
        }
        var conteudo = csv.toString().getBytes(StandardCharsets.UTF_8);
        var bytes = new byte[BOM.length + conteudo.length];
        System.arraycopy(BOM, 0, bytes, 0, BOM.length);
        System.arraycopy(conteudo, 0, bytes, BOM.length, conteudo.length);
        return bytes;
    }

    private static String texto(String valor) {
        if (valor == null) {
            return "";
        }
        var seguro = comecaComFormula(valor) ? "'" + valor : valor;
        if (seguro.contains(";") || seguro.contains("\"") || seguro.contains("\n") || seguro.contains("\r")) {
            return "\"" + seguro.replace("\"", "\"\"") + "\"";
        }
        return seguro;
    }

    private static boolean comecaComFormula(String valor) {
        return !valor.isEmpty() && "=+-@\t\r".indexOf(valor.charAt(0)) >= 0;
    }
}
