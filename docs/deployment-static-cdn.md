# Arquivos estáticos em outro endereço (CDN)

O Biblivre pode mandar o navegador buscar scripts, estilos, fontes e a interface SPA em outro endereço, mais perto dos leitores. As páginas, a API, as mídias digitais e os scripts gerados por biblioteca (`*.i18n.js`, `*.form.js`, `*.user_fields.js`) continuam vindo do Biblivre.

| Propriedade | Variável de ambiente | Padrão |
|---|---|---|
| `biblivre.static.base-url` | `BIBLIVRE_STATIC_BASE_URL` | vazio: o próprio Biblivre serve os arquivos |

Com `BIBLIVRE_STATIC_BASE_URL=https://estaticos.example`, o build do commit `97a3f30` pede `https://estaticos.example/97a3f30/static/scripts/jquery.js`.

- Publique os arquivos do build **antes** de subir o Biblivre dessa versão. Sem eles, as páginas abrem sem estilo nem scripts.
- O endereço precisa responder com `Access-Control-Allow-Origin: *`.
- Um build sem commit do Git usa no caminho a data do build, em segundos. Sem nenhum dos dois, a configuração é ignorada.
- Para voltar atrás, deixe a variável vazia e reinicie.
