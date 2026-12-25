import { EuiBasicTable } from '@elastic/eui'
import { useIntl } from 'react-intl'

import type { ReportTemplate } from '../../generated-sources'

const ReportTemplateTable = ({
  reports,
  onEdit,
  onDelete,
  onFill,
}: {
  reports: ReportTemplate[]
  onEdit: (report: ReportTemplate) => void
  onDelete: (report: ReportTemplate) => void
  onFill: (report: ReportTemplate) => void
}) => {
  const { formatMessage } = useIntl()

  return (
    <EuiBasicTable
      columns={[
        {
          field: 'name',
          name: formatMessage({
            defaultMessage: 'Título',
            id: 'app.reports.field.title',
          }),
          sortable: true,
        },
        {
          field: 'description',
          name: formatMessage({
            defaultMessage: 'Descrição',
            id: 'app.reports.field.description',
          }),
        },
        {
          name: formatMessage({
            defaultMessage: 'Ações',
            id: 'app.reports.table.actions',
          }),
          actions: [
            {
              name: formatMessage({
                defaultMessage: 'Editar',
                id: 'app.reports.table.edit',
              }),
              description: formatMessage({
                defaultMessage: 'Editar este modelo de relatório',
                id: 'app.reports.table.edit.description',
              }),
              type: 'icon',
              icon: 'pencil',
              onClick: onEdit,
            },
            {
              name: formatMessage({
                defaultMessage: 'Excluir',
                id: 'app.reports.table.delete',
              }),
              description: formatMessage({
                defaultMessage: 'Excluir este modelo de relatório',
                id: 'app.reports.table.delete.description',
              }),
              type: 'icon',
              icon: 'trash',
              onClick: onDelete,
            },
            {
              name: formatMessage({
                defaultMessage: 'Preencher',
                id: 'app.reports.table.fill',
              }),
              description: formatMessage({
                defaultMessage: 'Gerar um relatório',
                id: 'app.reports.table.fill.description',
              }),
              type: 'icon',
              icon: 'play',
              onClick: onFill,
              isPrimary: true,
            },
            // {
            //   name: "Histórico",
            //   description: "Baixar relatórios gerados anteriormente",
            //   type: "icon",
            //   icon: "tableOfContents",
            //   onClick: () => {},
            // },
          ],
        },
      ]}
      items={reports}
      noItemsMessage={formatMessage({
        defaultMessage: 'Nenhum modelo de relatório encontrado',
        id: 'app.reports.table.empty',
      })}
      rowHeader='name'
      tableCaption={formatMessage({
        defaultMessage: 'Modelos de relatório',
        id: 'app.reports.table.caption',
      })}
    />
  )
}

export default ReportTemplateTable
