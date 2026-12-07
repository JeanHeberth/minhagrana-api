package com.br.minhagranaapi.shared.migracao;

import static org.assertj.core.api.Assertions.assertThat;

import com.br.minhagranaapi.TestcontainersConfiguration;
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
}
