import { defineMessages } from 'react-intl'

export default defineMessages({
  unknownType: {
    defaultMessage: 'desconhecido',
    id: 'app.reports.parameter.unknown_type',
  },
  unexpectedError: {
    defaultMessage: 'Ocorreu um erro inesperado.',
    id: 'app.reports.error.unexpected',
  },
  deleted: {
    defaultMessage: 'Modelo de relatório excluído',
    id: 'app.reports.toast.deleted',
  },
  updated: {
    defaultMessage: 'Modelo de relatório atualizado',
    id: 'app.reports.toast.updated',
  },
  uploaded: {
    defaultMessage: 'Modelo de relatório criado',
    id: 'app.reports.toast.uploaded',
  },
  notAPdf: {
    defaultMessage:
      'o servidor não enviou um PDF. Sua sessão pode ter expirado: entre novamente e tente outra vez.',
    id: 'app.reports.fill.download.not_a_pdf',
  },
  filled: {
    defaultMessage: 'Relatório gerado',
    id: 'app.reports.toast.filled',
  },
})
