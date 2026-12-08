package com.br.minhagranaapi.auth.repository;

import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.auth.domain.RefreshToken;
import com.br.minhagranaapi.auth.domain.TentativasDeEmailDesconhecido;
import com.br.minhagranaapi.usuario.domain.Usuario;
import java.time.Instant;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class SessaoRepository {

    private final MongoTemplate mongo;

    public SessaoRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Usuario buscarUsuario(String email) {
        return mongo.findOne(query(Criteria.where("email").is(email)), Usuario.class);
    }

    public boolean registrarTentativa(Usuario usuario, int tentativas, Instant bloqueadoAte, Instant agora) {
        var estado = Criteria.where("id").is(usuario.getId())
                .and("senhaHash").is(usuario.getSenhaHash())
                .and("bloqueadoAte").is(usuario.getBloqueadoAte());
        if (usuario.getTentativasLogin() == 0) {
            estado.and("tentativasLogin").in(0, null);
        } else {
            estado.and("tentativasLogin").is(usuario.getTentativasLogin());
        }
        var mudanca = new Update().set("tentativasLogin", tentativas).set("bloqueadoAte", bloqueadoAte)
                .set("atualizadoEm", agora);
        return mongo.updateFirst(query(estado), mudanca, Usuario.class).getMatchedCount() == 1;
    }

    public TentativasDeEmailDesconhecido buscarTentativasDeEmailDesconhecido(String id) {
        return mongo.findById(id, TentativasDeEmailDesconhecido.class);
    }

    public boolean registrarTentativaDeEmailDesconhecido(TentativasDeEmailDesconhecido anterior,
            TentativasDeEmailDesconhecido novo) {
        if (anterior == null) {
            try {
                mongo.insert(novo);
                return true;
            } catch (DuplicateKeyException corrida) {
                return false;
            }
        }
        var estado = Criteria.where("id").is(anterior.id()).and("tentativas").is(anterior.tentativas())
                .and("expiraEm").is(anterior.expiraEm());
        var mudanca = new Update().set("tentativas", novo.tentativas()).set("bloqueadoAte", novo.bloqueadoAte())
                .set("expiraEm", novo.expiraEm());
        return mongo.updateFirst(query(estado), mudanca, TentativasDeEmailDesconhecido.class).getMatchedCount() == 1;
    }

    public boolean serializarSessoes(ObjectId usuarioId) {
        // A escrita comum impede que uma emissão ou rotação concorra com a revogação das sessões.
        return mongo.updateFirst(query(Criteria.where("_id").is(usuarioId)),
                new Update().inc("revisaoDasSessoes", 1), "usuarios").getMatchedCount() == 1;
    }

    public RefreshToken buscarToken(String hash) {
        return mongo.findOne(query(Criteria.where("tokenHash").is(hash)), RefreshToken.class);
    }

    public void inserir(RefreshToken token) {
        mongo.insert(token);
    }

    public void revogar(RefreshToken token, Instant agora, ObjectId substitutoId) {
        mongo.updateFirst(query(Criteria.where("id").is(token.id())),
                new Update().set("revogadoEm", agora).set("substituidoPor", substitutoId), RefreshToken.class);
    }

    public void revogarTodos(ObjectId usuarioId, Instant agora) {
        mongo.updateMulti(query(Criteria.where("usuarioId").is(usuarioId).and("revogadoEm").is(null)),
                new Update().set("revogadoEm", agora), RefreshToken.class);
    }
}
