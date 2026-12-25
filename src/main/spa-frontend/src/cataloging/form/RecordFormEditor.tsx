import {
  EuiCallOut,
  EuiFieldSearch,
  EuiFlexGroup,
  EuiSpacer,
  EuiTitle,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { useContext, useDeferredValue, useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import { useLegacyTranslator } from '../../legacy_translations/context'

import DatafieldAccordion from './DatafieldAccordion'
import FormTip from './FormTip'
import { matchesFilter } from './labels'
import { hasValues } from './model'
import { MarcRecordTypeContext } from './recordType'
import { groupIntoSections, isCoreField } from './sections'

import type { Dispatch, FC } from 'react'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

import type { RecordFormAction, RecordFormValues } from './model'
import type { FormSection, FormSectionId } from './sections'

type Props = {
  fields: CataloguingFormField[]
  values: RecordFormValues
  dispatch: Dispatch<RecordFormAction>
}

const RecordFormEditor: FC<Props> = ({ fields, values, dispatch }) => {
  const { formatMessage } = useIntl()
  const translator = useLegacyTranslator()
  const [filter, setFilter] = useState('')
  const deferredFilter = useDeferredValue(filter)
  const isFiltering = deferredFilter.trim() !== ''
  const recordType = useContext(MarcRecordTypeContext)

  // Fields that had values when the form opened go first in their section.
  // Fixed at mount so a field does not jump away while it is being typed in.
  const [initiallyFilled] = useState(
    () =>
      new Set(
        fields
          .filter((field) =>
            (values.datafields[field.datafield] ?? []).some(hasValues),
          )
          .map((field) => field.datafield),
      ),
  )

  const matchingFields = fields.filter((field) =>
    matchesFilter(translator, field, deferredFilter, recordType),
  )

  // A holding has a handful of fields, so they are listed open, without the
  // sections and the tip that help with the long bibliographic form.
  if (recordType === 'holding') {
    return (
      <EuiFlexGroup direction='column' gutterSize='s'>
        {matchingFields.map((field) => (
          <DatafieldAccordion
            key={field.datafield}
            isOpenByDefault
            dispatch={dispatch}
            field={field}
            occurrences={values.datafields[field.datafield] ?? []}
          />
        ))}
      </EuiFlexGroup>
    )
  }

  const sections = groupIntoSections(matchingFields, initiallyFilled)

  return (
    <EuiFlexGroup direction='column' gutterSize='l'>
      <FormTip />
      <EuiFieldSearch
        fullWidth
        isClearable
        aria-label={formatMessage({
          defaultMessage: 'Filtrar campos do formulário',
          id: 'cataloging.form.filter',
        })}
        placeholder={formatMessage({
          defaultMessage: 'Filtrar campos por nome ou número (ex.: 245)',
          id: 'cataloging.form.filter.placeholder',
        })}
        value={filter}
        onChange={(event) => setFilter(event.target.value)}
      />
      {sections.length === 0 && (
        <EuiCallOut
          announceOnMount
          iconType='magnify'
          size='s'
          text={
            <p>
              <FormattedMessage
                defaultMessage='Busque pelo número do campo (ex.: 245) ou por uma palavra do nome (ex.: título). Limpe o filtro para ver todos os campos.'
                id='cataloging.form.filter.empty.body'
              />
            </p>
          }
          title={
            <FormattedMessage
              defaultMessage='Nenhum campo corresponde ao filtro'
              id='cataloging.form.filter.empty'
            />
          }
        />
      )}
      {sections.map((section) => (
        <FormSectionGroup
          key={section.id}
          dispatch={dispatch}
          isFiltering={isFiltering}
          section={section}
          values={values}
        />
      ))}
    </EuiFlexGroup>
  )
}

type SectionProps = {
  section: FormSection
  values: RecordFormValues
  isFiltering: boolean
  dispatch: Dispatch<RecordFormAction>
}

const FormSectionGroup: FC<SectionProps> = ({
  section,
  values,
  isFiltering,
  dispatch,
}) => {
  const headingId = useGeneratedHtmlId({ prefix: `form-section-${section.id}` })

  return (
    <section aria-labelledby={headingId}>
      <EuiTitle size='xs'>
        <h3 id={headingId}>
          <SectionTitle id={section.id} />
        </h3>
      </EuiTitle>
      <EuiSpacer size='s' />
      <EuiFlexGroup direction='column' gutterSize='s'>
        {section.fields.map((field) => (
          <DatafieldAccordion
            // Filtering narrows the list to a few fields, so show them open;
            // the key remounts them when the filter is cleared. The values
            // live in the form reducer, so nothing typed is lost.
            key={`${field.datafield}-${isFiltering ? 'filtered' : 'all'}`}
            dispatch={dispatch}
            field={field}
            isOpenByDefault={isFiltering || isCoreField(field)}
            occurrences={values.datafields[field.datafield] ?? []}
          />
        ))}
      </EuiFlexGroup>
    </section>
  )
}

const SectionTitle: FC<{ id: FormSectionId }> = ({ id }) => {
  switch (id) {
    case 'title':
      return (
        <FormattedMessage
          defaultMessage='Título e autoria'
          id='cataloging.form.section.title'
        />
      )
    case 'publication':
      return (
        <FormattedMessage
          defaultMessage='Edição e publicação'
          id='cataloging.form.section.publication'
        />
      )
    case 'description':
      return (
        <FormattedMessage
          defaultMessage='Descrição física e série'
          id='cataloging.form.section.description'
        />
      )
    case 'numbers':
      return (
        <FormattedMessage
          defaultMessage='Números e classificação'
          id='cataloging.form.section.numbers'
        />
      )
    case 'subjects':
      return (
        <FormattedMessage
          defaultMessage='Assuntos'
          id='cataloging.form.section.subjects'
        />
      )
    case 'notes':
      return (
        <FormattedMessage
          defaultMessage='Notas'
          id='cataloging.form.section.notes'
        />
      )
    case 'other':
      return (
        <FormattedMessage
          defaultMessage='Entradas secundárias e outros'
          id='cataloging.form.section.other'
        />
      )
  }
}

export default RecordFormEditor
