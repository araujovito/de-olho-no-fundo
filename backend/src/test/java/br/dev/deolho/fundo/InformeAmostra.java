package br.dev.deolho.fundo;

import java.io.*;
import java.nio.charset.Charset;
import java.time.YearMonth;
import java.util.zip.*;

final class InformeAmostra {
    static byte[] zip(YearMonth mes, String linha) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            String sufixo = InformeCvm.MES.format(mes) + ".csv";
            zip.putNextEntry(new ZipEntry("inf_mensal_fiagro_subclasse_" + sufixo));
            zip.write("não é o informe de classe".getBytes(Charset.forName("windows-1252")));
            zip.closeEntry();
            zip.putNextEntry(new ZipEntry("inf_mensal_fiagro_" + sufixo));
            zip.write(("CNPJ_Classe;Nome_Classe;Data_Referencia;Data_Entrega;Versao;Codigo_ISIN;"
                    + "Patrimonio_Liquido;Valor_Patrimonial_Cotas;Numero_Cotistas;Cotas_Emitidas\r\n"
                    + linha).getBytes(Charset.forName("windows-1252")));
            zip.closeEntry();
        }
        return bytes.toByteArray();
    }

    static String linha(YearMonth mes, int versao, int cotistas) {
        return "42479593000160;\"Fundo; agrícola \"\"teste\"\"\";" + mes.atDay(1) + ";" + mes.plusMonths(1).atDay(12)
                + ";" + versao + ";BRRURAR01M16;10023.00;10.23;" + cotistas + ";1000";
    }
}
