package com.br.minhagranaapi.shared.migracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.br.minhagranaapi.TestcontainersConfiguration;
import com.mongodb.MongoWriteException;
import java.util.ArrayList;
import java.util.List;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

/** Migrações Mongock rodam na subida: índices da seção 5.2 e categorias padrão da seção 5.4. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MigracoesIT {

    @Autowired
    private MongoTemplate mongo;

    private List<Document> indices(String colecao) {
        return mongo.getCollection(colecao).listIndexes().into(new ArrayList<>());
    }

    private Document indice(String colecao, Document chave) {
        return indices(colecao).stream()
                .filter(i -> i.get("key", Document.class).equals(chave))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Índice " + chave.toJson() + " não existe em " + colecao));
    }

    @Test
    void emailDoUsuarioEUnico() {
        assertThat(indice("usuarios", new Document("email", 1)).getBoolean("unique")).isTrue();
    }

    @Test
    void nomeDaContaEUnicoPorUsuario() {
        var chave = new Document("usuarioId", 1).append("nome", 1);
        assertThat(indice("contas", chave).getBoolean("unique")).isTrue();
    }

    @Test
    void categoriaEUnicaPorUsuarioTipoENome() {
        var chave = new Document("usuarioId", 1).append("tipo", 1).append("nome", 1);
        assertThat(indice("categorias", chave).getBoolean("unique")).isTrue();
    }

    @Test
    void indicesDeConsultaDeLancamentos() {
        indice("lancamentos", new Document("usuarioId", 1).append("data", -1));
        indice("lancamentos", new Document("usuarioId", 1).append("contaId", 1));
        indice("lancamentos", new Document("usuarioId", 1).append("categoriaId", 1).append("data", -1));
        indice("lancamentos", new Document("transferenciaId", 1));
        indice("lancamentos", new Document("parcelamento.id", 1));
    }

    @Test
    void orcamentoEUnicoPorUsuarioCategoriaEMes() {
        var chave = new Document("usuarioId", 1).append("categoriaId", 1).append("mes", 1);
        assertThat(indice("orcamentos", chave).getBoolean("unique")).isTrue();
    }

    @Test
    void tokensTemHashUnicoETtlNaExpiracao() {
        for (var colecao : List.of("refresh_tokens", "tokens_recuperacao")) {
            assertThat(indice(colecao, new Document("tokenHash", 1)).getBoolean("unique")).isTrue();
            var ttl = (Number) indice(colecao, new Document("expiraEm", 1)).get("expireAfterSeconds");
            assertThat(ttl).isNotNull();
            assertThat(ttl.longValue()).isZero();
        }
    }

    @Test
    void validaOsTiposDosDocumentosSemImpedirCategoriasGlobais() {
        for (var colecao : V001CriarIndices.COLECOES) {
            var opcoes = mongo.getDb().listCollections().filter(new Document("name", colecao)).first()
                    .get("options", Document.class);
            assertThat(opcoes.get("validator", Document.class)).containsKey("$jsonSchema");
        }
        assertThatThrownBy(() -> mongo.getCollection("contas").insertOne(new Document("usuarioId", "id-em-texto")))
                .isInstanceOfSatisfying(MongoWriteException.class, erro -> assertThat(erro.getCode()).isEqualTo(121));
        assertThat(mongo.count(Query.query(Criteria.where("usuarioId").isNull()), "categorias")).isEqualTo(18);
    }

    @Test
    void criaAsCategoriasPadraoUmaVezSo() {
        var padrao = Query.query(Criteria.where("usuarioId").isNull());

        var despesas = mongo.find(Query.query(Criteria.where("usuarioId").isNull().and("tipo").is("DESPESA")),
                Document.class, "categorias").stream().map(d -> d.getString("nome")).toList();
        var receitas = mongo.find(Query.query(Criteria.where("usuarioId").isNull().and("tipo").is("RECEITA")),
                Document.class, "categorias").stream().map(d -> d.getString("nome")).toList();

        assertThat(mongo.count(padrao, "categorias")).isEqualTo(18);
        assertThat(despesas).containsExactlyInAnyOrder("Alimentação", "Mercado", "Moradia", "Transporte",
                "Saúde", "Educação", "Lazer", "Compras", "Assinaturas", "Contas e serviços", "Impostos e taxas",
                "Outros");
        assertThat(receitas).containsExactlyInAnyOrder("Salário", "Freelance", "Investimentos", "Presente",
                "Reembolso", "Outros");
        assertThat(mongo.find(padrao, Document.class, "categorias"))
                .allSatisfy(c -> assertThat(c.getBoolean("ativa")).isTrue());
    }

    @Test
    void v005AplicaIconeECorNasCategoriasPadraoJaExistentesSemTocarNasPersonalizadas() {
        var padraoMercado = Query.query(Criteria.where("usuarioId").isNull().and("tipo").is("DESPESA")
                .and("nome").is("Mercado"));
        var outrosReceita = Query.query(Criteria.where("usuarioId").isNull().and("tipo").is("RECEITA")
                .and("nome").is("Outros"));
        var antigo = new org.springframework.data.mongodb.core.query.Update().unset("icone").unset("cor");
        mongo.updateMulti(Query.query(Criteria.where("usuarioId").isNull()), antigo, "categorias");
        var personalizada = new Document("usuarioId", new org.bson.types.ObjectId()).append("nome", "Mercado")
                .append("tipo", "DESPESA").append("ativa", true);
        mongo.insert(personalizada, "categorias");

        new V005IconeECorDasCategoriasPadrao().executar(mongo);

        var mercado = mongo.findOne(padraoMercado, Document.class, "categorias");
        assertThat(mercado.getString("icone")).isEqualTo("shopping_cart");
        assertThat(mercado.getString("cor")).isEqualTo("#D98A00");
        var outros = mongo.findOne(outrosReceita, Document.class, "categorias");
        assertThat(outros.getString("icone")).isEqualTo("more_horiz");
        assertThat(outros.getString("cor")).isEqualTo("#757575");
        assertThat(mongo.find(Query.query(Criteria.where("usuarioId").isNull()), Document.class, "categorias"))
                .hasSize(18).allSatisfy(c -> {
                    assertThat(c.getString("icone")).isNotBlank();
                    assertThat(c.getString("cor")).matches("^#[0-9A-F]{6}$");
                });
        var intocada = mongo.findOne(Query.query(Criteria.where("_id").is(personalizada.get("_id"))),
                Document.class, "categorias");
        assertThat(intocada).doesNotContainKeys("icone", "cor");
        mongo.remove(Query.query(Criteria.where("_id").is(personalizada.get("_id"))), "categorias");
    }

    @Test
    void categoriasPadraoSobemComIconeECorAposAsMigracoes() {
        assertThat(mongo.find(Query.query(Criteria.where("usuarioId").isNull()), Document.class, "categorias"))
                .hasSize(18).allSatisfy(c -> {
                    assertThat(c.getString("icone")).isNotBlank();
                    assertThat(c.getString("cor")).matches("^#[0-9A-F]{6}$");
                });
    }
}
