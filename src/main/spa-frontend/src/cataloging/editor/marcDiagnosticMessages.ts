import { defineMessages } from 'react-intl'

import type { IntlShape } from 'react-intl'

import type {
  MarcDiagnostic,
  MarcDiagnosticCode,
} from '../../api-helpers/cataloging/types'

const messages = defineMessages<MarcDiagnosticCode>({
  line_ignored: {
    defaultMessage:
      'Linha curta demais: ela é ignorada. Cada linha começa com a tag de 3 dígitos, um espaço e o conteúdo.',
    id: 'cataloging.marc.diagnostic.line_ignored',
  },
  invalid_tag: {
    defaultMessage:
      'A tag deve ter 3 dígitos (ou LDR para o líder). Esta linha será descartada.',
    id: 'cataloging.marc.diagnostic.invalid_tag',
  },
  missing_tag_separator: {
    defaultMessage:
      'Falta um espaço depois da tag; o caractere aqui é descartado e os indicadores são lidos a partir do próximo.',
    id: 'cataloging.marc.diagnostic.missing_tag_separator',
  },
  empty_leader: {
    defaultMessage: 'Informe o líder depois de LEADER.',
    id: 'cataloging.marc.diagnostic.empty_leader',
  },
  invalid_leader_length: {
    defaultMessage:
      'O líder deve ter 24 caracteres, mas tem {argument}. Um líder padrão será usado no lugar dele.',
    id: 'cataloging.marc.diagnostic.invalid_leader_length',
  },
  missing_indicators: {
    defaultMessage:
      'Faltam os dois indicadores (use _ para indicador vazio) e não há subcampo. Esta linha será descartada.',
    id: 'cataloging.marc.diagnostic.missing_indicators',
  },
  invalid_indicator: {
    defaultMessage: 'Indicador deve ser um dígito ou _ (vazio).',
    id: 'cataloging.marc.diagnostic.invalid_indicator',
  },
  empty_datafield: {
    defaultMessage: 'Campo sem subcampo (ex.: |aTexto): ele será descartado.',
    id: 'cataloging.marc.diagnostic.empty_datafield',
  },
  text_before_subfield: {
    defaultMessage:
      'Texto antes do primeiro subcampo: comece com {argument} e o código do subcampo (ex.: {argument}a). Do contrário, a primeira letra vira o código.',
    id: 'cataloging.marc.diagnostic.text_before_subfield',
  },
  mixed_subfield_delimiter: {
    defaultMessage:
      'Este registro separa subcampos com {argument}; use o mesmo delimitador em todas as linhas.',
    id: 'cataloging.marc.diagnostic.mixed_subfield_delimiter',
  },
  empty_subfield: {
    defaultMessage: 'Subcampo vazio: ele será descartado.',
    id: 'cataloging.marc.diagnostic.empty_subfield',
  },
  invalid_subfield_code: {
    defaultMessage:
      'Código de subcampo deve ser uma letra minúscula ou um dígito.',
    id: 'cataloging.marc.diagnostic.invalid_subfield_code',
  },
})

export function formatMarcDiagnostic(
  intl: IntlShape,
  diagnostic: MarcDiagnostic,
): string {
  return intl.formatMessage(messages[diagnostic.code], {
    argument: diagnostic.argument ?? '',
  })
}
