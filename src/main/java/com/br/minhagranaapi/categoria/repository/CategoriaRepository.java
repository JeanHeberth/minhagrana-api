package com.br.minhagranaapi.categoria.repository;

import static org.springframework.data.mongodb.core.query.Query.query;

import com.br.minhagranaapi.categoria.domain.Categoria;
import com.br.minhagranaapi.categoria.domain.TipoCategoria;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Collation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

/**
 * Visíveis ao usuário são as categorias padrão (usuarioId nulo) e as dele. Alterações só alcançam as
 * personalizadas do próprio usuário, então padrão e categorias de outros nunca são modificadas (RN05, RN08).
 */
@Repository
public class CategoriaRepository {

    private final MongoTemplate mongo;

    public CategoriaRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public List<Categoria> listarVisiveis(String usuarioId, TipoCategoria tipo, boolean apenasAtivas) {
        var criterio = visiveis(usuarioId);
        if (tipo != null) {
            criterio.and("tipo").is(tipo.name());
        }
        if (apenasAtivas) {
            criterio.and("ativa").is(true);
        }
        var consulta = query(criterio).with(Sort.by("tipo", "nome")).collation(Collation.of("pt").strength(2));
        return mongo.find(consulta, Categoria.class);
    }

    public Optional<Categoria> buscarVisivel(String usuarioId, String id) {
        var criterio = visiveis(usuarioId).and("_id").is(new ObjectId(id));
        return Optional.ofNullable(mongo.findOne(query(criterio), Categoria.class));
    }

    public boolean nomeDePadrao(TipoCategoria tipo, String nome) {
        return mongo.exists(query(Criteria.where("usuarioId").is(null).and("tipo").is(tipo.name()).and("nome").is(nome)),
                Categoria.class);
    }

    public Categoria inserir(Categoria categoria) {
        return mongo.insert(categoria);
    }

    /** Grava os campos editáveis e devolve a categoria atualizada, ou null se ela não existir mais. */
    public Categoria atualizar(Categoria categoria) {
        var mudanca = new Update().set("nome", categoria.getNome()).set("tipo", categoria.getTipo().name())
                .set("atualizadoEm", categoria.getAtualizadoEm());
        definirOuRemover(mudanca, "icone", categoria.getIcone());
        definirOuRemover(mudanca, "cor", categoria.getCor());
        return mongo.findAndModify(query(daPessoa(categoria.getUsuarioId(), categoria.getId())), mudanca,
                FindAndModifyOptions.options().returnNew(true), Categoria.class);
    }

    public boolean alterarAtiva(String usuarioId, String id, boolean ativa, Instant agora) {
        var mudanca = new Update().set("ativa", ativa).set("atualizadoEm", agora);
        return mongo.updateFirst(query(daPessoa(usuarioId, id)), mudanca, Categoria.class).getMatchedCount() == 1;
    }

    public boolean possuiLancamentos(String usuarioId, String id) {
        return mongo.exists(query(Criteria.where("usuarioId").is(new ObjectId(usuarioId))
                .and("categoriaId").is(new ObjectId(id))), "lancamentos");
    }

    public boolean remover(String usuarioId, String id) {
        return mongo.remove(query(daPessoa(usuarioId, id)), Categoria.class).getDeletedCount() == 1;
    }

    private static void definirOuRemover(Update mudanca, String campo, String valor) {
        if (valor == null) {
            mudanca.unset(campo);
        } else {
            mudanca.set(campo, valor);
        }
    }

    private static Criteria visiveis(String usuarioId) {
        return new Criteria().orOperator(Criteria.where("usuarioId").is(new ObjectId(usuarioId)),
                Criteria.where("usuarioId").is(null));
    }

    private static Criteria daPessoa(String usuarioId, String id) {
        return Criteria.where("_id").is(new ObjectId(id)).and("usuarioId").is(new ObjectId(usuarioId));
    }
}
