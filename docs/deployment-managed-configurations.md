# Configurações controladas pelo servidor

Por padrão, o administrador da biblioteca controla todas as configurações, como convém a quem instala o Biblivre por conta própria. Quem hospeda o Biblivre para outras bibliotecas pode reservar para si as que afetam o servidor inteiro.

| Propriedade | Variável de ambiente | Padrão |
|---|---|---|
| `biblivre.configurations.managed` | `BIBLIVRE_CONFIGURATIONS_MANAGED` | `false` |

Com `true`, em **Administração > Configurações** de cada biblioteca:

- Somem o caminho dos backups (`general.backup_path`), o limite de resultados (`search.result_limit`) e a opção de multi-bibliotecas (`general.multi_schema`). O servidor também recusa alterações enviadas sem passar pela tela.
- Vale sempre o valor da administração global. Um valor que a biblioteca tenha salvo antes é ignorado, mas não apagado: volta a valer se a variável for desligada.
- Resultados por página aceita no máximo 100. Um valor maior já salvo continua valendo até ser alterado.

A administração global do multi-bibliotecas continua podendo mudar tudo.

## Antes de ligar

- **Ative o multi-bibliotecas primeiro.** Sem ele não há administração global, e essas configurações só podem ser alteradas direto no banco, na tabela `global.configurations`.
- **Confira os caminhos de backup próprios.** Os próximos backups dessas bibliotecas irão para a pasta global, e os arquivos da pasta antiga deixam de aparecer na restauração.

Reinicie o Biblivre depois de mudar a variável.
