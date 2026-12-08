package com.br.minhagranaapi.auth.api;

import com.br.minhagranaapi.auth.service.RecuperacaoSenhaService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${minhagrana.api.rotas.auth}")
public class RecuperacaoSenhaController {

    public RecuperacaoSenhaController(RecuperacaoSenhaService recuperacao) {
    }
}
