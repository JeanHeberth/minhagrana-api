package com.br.minhagranaapi.auth.repository;

import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.auth.domain.RefreshToken;
import com.br.minhagranaapi.auth.domain.TokenRecuperacao;
import com.br.minhagranaapi.usuario.domain.Usuario;
import java.time.Instant;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class RecuperacaoSenhaRepository {

    private final MongoTemplate mongo;

    public RecuperacaoSenhaRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Usuario buscarUsuario(String email) {
        return mongo.findOne(query(Criteria.where("email").is(email)), Usuario.class);
    }

    public void inserir(TokenRecuperacao token) {
        mongo.insert(token);
    }

    /** Marca o token como usado numa única operação atômica: dois pedidos com o mesmo token não passam juntos. */
    public TokenRecuperacao consumir(String tokenHash, Instant agora) {
        var valido = Criteria.where("tokenHash").is(tokenHash).and("usadoEm").is(null).and("expiraEm").gt(agora);
        return mongo.findAndModify(query(valido), new Update().set("usadoEm", agora),
                FindAndModifyOptions.options().returnNew(true), TokenRecuperacao.class);
    }

    /** Nova senha zera o bloqueio de login e mexe em revisaoDasSessoes, serializando com login e refresh. */
    public void trocarSenha(ObjectId usuarioId, String senhaHash, Instant agora) {
        mongo.updateFirst(query(Criteria.where("_id").is(usuarioId)), new Update()
                .set("senhaHash", senhaHash).set("tentativasLogin", 0).set("bloqueadoAte", null)
                .set("atualizadoEm", agora).inc("revisaoDasSessoes", 1), Usuario.class);
    }

    /** Revoga todos os refresh tokens (RN17) e invalida os outros links de recuperação pendentes. */
    public void revogarSessoesETokens(ObjectId usuarioId, Instant agora) {
        mongo.updateMulti(query(Criteria.where("usuarioId").is(usuarioId).and("revogadoEm").is(null)),
                new Update().set("revogadoEm", agora), RefreshToken.class);
        mongo.updateMulti(query(Criteria.where("usuarioId").is(usuarioId).and("usadoEm").is(null)),
                new Update().set("usadoEm", agora), TokenRecuperacao.class);
    }
}
