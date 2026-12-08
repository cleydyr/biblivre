# Preenchimento da catalogação por ISBN

Na catalogação bibliográfica, a aba **Formulário** pode mostrar o campo **Preencher por ISBN**. O catalogador informa um ISBN-10 ou ISBN-13 (com ou sem hífens) e clica em **Buscar**. O Biblivre consulta um provedor externo e preenche o formulário com os campos MARC21 devolvidos.

- Se o campo ISBN estiver vazio, usa o primeiro 020 $a já digitado no formulário.
- Cada campo MARC devolvido substitui todas as ocorrências desse campo no formulário. Se algum deles já tiver valor, o Biblivre pede confirmação antes de substituir.
- Campos que o provedor não devolve ficam intactos.
- Nada é salvo automaticamente: o catalogador revisa e salva como de costume.

A consulta é feita pelo servidor (`GET /api/v2/cataloging/isbn_lookup/{isbn}`) e exige a permissão de salvar registros bibliográficos. A API key nunca chega ao navegador.

## Configuração

A funcionalidade vem **desabilitada**. Ela é configurada por servidor, em `application.yml` ou por variáveis de ambiente:

| Propriedade | Variável de ambiente | Padrão | Descrição |
|---|---|---|---|
| `biblivre.cataloging.isbn-lookup.provider` | `BIBLIVRE_CATALOGING_ISBN_LOOKUP_PROVIDER` | `none` | `none`, ou um ou mais provedores separados por vírgula, consultados em ordem (ex.: `google-books,open-library,cbl`). Disponíveis: `google-books`, `open-library`, `cbl`, `isbndb`, `http` |
| `biblivre.cataloging.isbn-lookup.api-key` | `BIBLIVRE_CATALOGING_ISBN_LOOKUP_API_KEY` | vazio | Chave enviada ao provedor (obrigatória para `isbndb`) |
| `biblivre.cataloging.isbn-lookup.base-url` | `BIBLIVRE_CATALOGING_ISBN_LOOKUP_BASE_URL` | URL do provedor | Substitui a URL do provedor (proxy, testes). Só pode ser usada com um único provedor |
| `biblivre.cataloging.isbn-lookup.http-base-url` | `BIBLIVRE_CATALOGING_ISBN_LOOKUP_HTTP_BASE_URL` | vazio | URL do serviço consultado pelo provedor `http` (obrigatória para ele). Vale só para esse provedor, então pode ser combinada com os demais |
| `biblivre.cataloging.isbn-lookup.connect-timeout` | `BIBLIVRE_CATALOGING_ISBN_LOOKUP_CONNECT_TIMEOUT` | `2s` | Tempo máximo para conectar |
| `biblivre.cataloging.isbn-lookup.read-timeout` | `BIBLIVRE_CATALOGING_ISBN_LOOKUP_READ_TIMEOUT` | `5s` | Tempo máximo para a resposta |

Um nome de provedor desconhecido impede a aplicação de iniciar, com a lista dos provedores disponíveis na mensagem de erro.

Exemplo com Docker Compose:

```yaml
environment:
  BIBLIVRE_CATALOGING_ISBN_LOOKUP_PROVIDER: google-books,open-library,cbl
  BIBLIVRE_CATALOGING_ISBN_LOOKUP_API_KEY: ${GOOGLE_BOOKS_API_KEY}
```

### Vários provedores

Com mais de um provedor, o Biblivre consulta o primeiro e passa ao seguinte quando ele falha (indisponível, tempo esgotado, chave recusada) ou não conhece o ISBN. A resposta informa qual provedor encontrou o livro. A consulta só responde "não encontrado" quando algum provedor respondeu sem o livro; se todos falharam, responde HTTP 503.

Cada falha de provedor fica no log, mesmo quando o seguinte resolve a consulta:

- `WARN ISBN provider … failed`: o provedor está indisponível, demorou demais ou excedeu a cota. Costuma ser passageiro.
- `ERROR ISBN provider … rejected the request; check its API key and the key's restrictions`: o provedor recusou a chave (por exemplo `API_KEY_IP_ADDRESS_BLOCKED`, `API_KEY_HTTP_REFERRER_BLOCKED` ou `API_KEY_INVALID`). Não se resolve sozinho: corrija a chave ou as restrições dela.

Recomendação: `google-books,open-library,cbl`. O Open Library e a CBL não usam chave, então a consulta continua se a chave do Google parar de valer. A CBL fica por último para cobrir ISBNs brasileiros que os outros não conhecem: o primeiro provedor que devolve um título encerra a consulta, e um registro curto da CBL impediria o Google ou o Open Library de completar os campos.

## Provedores

### `google-books`

[Google Books API](https://developers.google.com/books), o catálogo por trás do Google Play Livros. Boa cobertura de títulos brasileiros, com resumo, idioma e categorias.

Sem chave, as requisições usam uma cota anônima compartilhada que costuma estar esgotada (a API responde HTTP 429 e o Biblivre mostra a mensagem de erro de consulta). Na prática, configure uma chave:

1. No [Google Cloud Console](https://console.cloud.google.com/), crie ou escolha um projeto.
2. Em **APIs e serviços → Biblioteca**, ative a **Books API**.
3. Em **APIs e serviços → Credenciais**, crie uma **chave de API**:
   - Em **Restrições de API**, limite a chave à Books API.
   - Em **Restrições de aplicativo**, prefira **Nenhuma**. A chave fica só no servidor (nunca chega ao navegador) e a restrição de API já impede o uso em outros serviços; defina também uma cota diária para a Books API em **Cotas**.
   - **Endereços IP** também funciona, mas a consulta passa a ser recusada (HTTP 403, `API_KEY_IP_ADDRESS_BLOCKED` no log) assim que o IP de saída do servidor muda, por exemplo numa troca de servidor ou de provedor de hospedagem. Use só se o IP de saída for fixo.
   - **Não** use **Sites** (referenciadores HTTP): a consulta parte do servidor, sem cabeçalho `Referer`, e o Google recusa com HTTP 403 (`API_KEY_HTTP_REFERRER_BLOCKED` no log do Biblivre).
4. Defina a chave em `BIBLIVRE_CATALOGING_ISBN_LOOKUP_API_KEY`.

### `open-library`

[Open Library Books API](https://openlibrary.org/dev/docs/api/books), mantida pelo Internet Archive. Não usa chave. Traz local de publicação e menção de responsabilidade, mas não traz resumo nem idioma, e os assuntos são etiquetas livres.

### `isbndb`

[ISBNdb API v2](https://isbndb.com/isbndb-api-documentation-v2), base comercial com dezenas de milhões de títulos. **Exige assinatura paga**: sem `BIBLIVRE_CATALOGING_ISBN_LOOKUP_API_KEY`, toda consulta falha com erro de consulta. A chave vai no cabeçalho `Authorization`, nunca na URL.

O plano Basic usa `https://api2.isbndb.com` (padrão). Os planos Premium e Pro usam outro endereço (`https://api.premium.isbndb.com`, `https://api.pro.isbndb.com`); configure-o em `BIBLIVRE_CATALOGING_ISBN_LOOKUP_BASE_URL`. Ao exceder a cota diária a API responde HTTP 429.

Sem chave, ou com uma chave recusada (HTTP 401/403, assinatura vencida), o log mostra `ERROR ISBN provider isbndb rejected the request`.

Como há uma única `api-key`, o ISBNdb não pode ser combinado com `google-books` (cada um receberia a chave do outro). Combine-o com provedores que não usam chave: `isbndb,open-library,cbl`. Com os planos Premium e Pro, que exigem `base-url`, o ISBNdb precisa ser o único provedor.

Traz edição, idioma, resumo (o HTML da sinopse é convertido em texto) e assuntos, mas não traz subtítulo separado nem local de publicação.

### `cbl`

Pesquisa pública de ISBN da [Câmara Brasileira do Livro](https://www.cblservicos.org.br/isbn/pesquisa/), a agência brasileira do ISBN. Não usa chave. A consulta é `POST /api/search/isbn`, com o ISBN no campo `q` e a busca restrita a `FormattedKey` e `RowKey` — o mesmo pedido da página pública.

Cobre os ISBNs atribuídos no Brasil, inclusive registros recentes que ainda não aparecem no Google Books nem no Open Library. Não traz resumo nem número de páginas. Em registros antigos faltam com frequência autor, idioma e ano.

O ano de publicação é o campo `Ano`. `Date` é a data em que o ISBN foi atribuído e não entra no registro. O assunto `Assunto não informado` ou `Não Utilizado` é ignorado. Quando `Profissoes` tem um item para cada nome em `Authors`, a função vai para a menção de responsabilidade (245 $c); 100 e 700 ficam só com o nome, na ordem devolvida. Se as duas listas tiverem tamanhos diferentes, a função é omitida. Havendo vários idiomas, só o primeiro que tem código ISO 639-2/B vai para 041 (por exemplo `português (Brasil)` vira `por`); nomes sem código bibliográfico, como Nheengatu e Libras, são ignorados. Coleção (`Colection`), formato (`Veiculacao`) e países (`Countries`) não são copiados: os países não são o local de publicação.

### `http`

Um serviço HTTP próprio que devolve registros MARC21 completos, por exemplo um intermediário para o catálogo de outra biblioteca. Não tem endereço padrão: informe-o em `BIBLIVRE_CATALOGING_ISBN_LOOKUP_HTTP_BASE_URL` (ex.: `http://localhost:8099`). Sem ele, a aplicação não inicia quando `http` está na lista de provedores.

A consulta é `GET {url}/isbn/{isbn}`. A resposta é um JSON com a lista `resultados`; cada item traz o registro em `marc`, um campo por linha:

```json
{
  "resultados": [
    {
      "marc": "000 00798cam a22002657  4500\n020 __ |a 9788534704236 (broch.)\n100 1_ |a Maurício, George.\n245 12 |a O candomblé bem explicado : |b (nações bantu, iorubá e fon)"
    }
  ]
}
```

Cada linha é a tag, os dois indicadores (`_` para indicador em branco) e os subcampos, iniciados por `|`. As demais propriedades da resposta (como `capa`) são ignoradas. Uma lista vazia significa que o serviço não conhece o ISBN; uma resposta de erro (HTTP 4xx ou 5xx) conta como falha do provedor.

Os campos do registro são copiados como vieram, com indicadores e pontuação, e não se limitam aos da tabela abaixo. Ficam de fora os que descrevem o exemplar da biblioteca de origem: os campos de controle (001 a 008), a localização (852) e os campos de uso local (09X, 59X, 69X e 9XX). Havendo vários resultados, vale o que tem o ISBN consultado em 020 $a.

## Campos MARC21 preenchidos

| Campo | Conteúdo | Google Books | Open Library | ISBNdb | CBL |
|---|---|---|---|---|---|
| 020 $a | ISBN (ISBN-13 do provedor quando houver) | sim | sim | sim | sim |
| 041 $a | Idioma (ISO 639-2/B, ex.: `por`) | sim | — | sim | primeiro idioma reconhecido |
| 100 $a | Primeiro autor | sim | sim | sim | primeiro nome |
| 245 $a $b $c | Título, subtítulo, menção de responsabilidade | sim | sim | título e menção de responsabilidade | sim; a função entra em $c quando acompanha cada nome |
| 250 $a | Edição | — | — | sim | — |
| 260 $a $b $c | Local, editora, ano | editora e ano | sim | editora e ano | editora e ano (`Ano`) |
| 300 $a | Número de páginas (`N p.`) | sim | sim | sim | — |
| 520 $a | Resumo | sim | — | sim | — |
| 650 $a | Assuntos (até 10, 2º indicador `4`) | sim | sim | sim | um assunto, quando informado |
| 700 $a | Demais autores | sim | sim | sim | demais nomes |

O provedor `http` não segue esta tabela: copia os campos do registro recebido.

Os nomes de autor chegam na ordem direta ("George Orwell"). Ajuste para a forma de entrada da biblioteca ("Orwell, George") antes de salvar.

## Novos provedores

Um provedor é um bean Spring que implementa `biblivre.cataloging.isbnlookup.IsbnMetadataProvider`: devolve um `Record` MARC21 (marc4j) para um ISBN já normalizado e validado. O nome retornado por `name()` passa a ser aceito em `biblivre.cataloging.isbn-lookup.provider`. Para que o próximo provedor da lista seja consultado, lance uma exceção quando o provedor falhar; use `IsbnLookupException` com `Reason.PROVIDER_REJECTED` quando a falha for de credencial, para que ela seja registrada como erro. Para reaproveitar o mapeamento existente, converta a resposta em `BookMetadata` e use `BookMetadataMarcMapper.toRecord`.
