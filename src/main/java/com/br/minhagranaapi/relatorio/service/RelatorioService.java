package com.br.minhagranaapi.relatorio.service;

import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import com.br.minhagranaapi.relatorio.repository.RelatorioRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RelatorioService {

    private final RelatorioRepository relatorios;
    private final Clock relogio;

    public RelatorioService(RelatorioRepository relatorios, Clock relogio) {
        this.relatorios = relatorios;
        this.relogio = relogio;
    }

    public RelatorioDeCategorias categorias(String usuarioId, LocalDate inicio, LocalDate fim, TipoCategoria tipo) {
        throw new UnsupportedOperationException();
    }

    public List<MesDaEvolucao> evolucao(String usuarioId, Integer meses) {
        throw new UnsupportedOperationException();
    }

    public ExportacaoCsv exportar(String usuarioId, LocalDate inicio, LocalDate fim) {
        throw new UnsupportedOperationException();
    }
}
