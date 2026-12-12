package com.br.minhagranaapi.usuario.repository;

import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.shared.seguranca.HashSha256;
import com.br.minhagranaapi.usuario.domain.Usuario;
import java.time.Instant;
import java.util.List;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class PerfilRepository {

    private static final List<String> COLECOES_COM_DONO = List.of(
            "contas", "categorias", "lancamentos", "orcamentos", "refresh_tokens", "tokens_recuperacao");

    private final MongoTemplate mongo;

    public PerfilRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Usuario alterarNome(String id, String nome, Instant agora) {
        var mudanca = new Update().set("nome", nome).set("atualizadoEm", agora);
        return mongo.findAndModify(query(Criteria.where("id").is(id)), mudanca,
                FindAndModifyOptions.options().returnNew(true), Usuario.class);
    }

    public boolean trocarSenha(Usuario usuario, String novoHash, Instant agora) {
        var mudanca = new Update().set("senhaHash", novoHash).set("atualizadoEm", agora)
                .inc("revisaoDasSessoes", 1);
        return mongo.updateFirst(query(comSenhaAtual(usuario)), mudanca, Usuario.class).getMatchedCount() == 1;
    }

    public boolean removerConta(Usuario usuario) {
        if (mongo.remove(query(comSenhaAtual(usuario)), Usuario.class).getDeletedCount() == 0) {
            return false;
        }

        var dadosDoUsuario = query(Criteria.where("usuarioId").is(new ObjectId(usuario.getId())));
        COLECOES_COM_DONO.forEach(colecao -> mongo.remove(dadosDoUsuario, colecao));
        mongo.remove(query(Criteria.where("_id").is(HashSha256.calcular(usuario.getEmail()))),
                "tentativas_email_desconhecido");
        return true;
    }

    private static Criteria comSenhaAtual(Usuario usuario) {
        return Criteria.where("id").is(usuario.getId()).and("senhaHash").is(usuario.getSenhaHash());
    }
}
