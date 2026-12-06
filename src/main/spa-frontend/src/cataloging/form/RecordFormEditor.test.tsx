import { EuiProvider } from '@elastic/eui'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useReducer } from 'react'
import { IntlProvider } from 'react-intl'
import { describe, expect, it, vi } from 'vitest'

import {
  fromMarcJson,
  recordFormReducer,
  toMarcJson,
  withFormFields,
} from './model'
import RecordFormEditor from './RecordFormEditor'

import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

const fields = [
  {
    material_type: ['book'],
    datafield: '245',
    collapsed: false,
    repeatable: false,
    indicator1: ['0', '1'],
    subfields: [
      {
        subfield: 'a',
        datafield: '245',
        autocomplete_type: 'disabled',
        collapsed: false,
        repeatable: false,
        sortOrder: 1,
      },
    ],
    sortOrder: 245,
  },
  {
    material_type: ['book'],
    datafield: '650',
    collapsed: false,
    repeatable: true,
    subfields: [
      {
        subfield: 'a',
        datafield: '650',
        autocomplete_type: 'disabled',
        collapsed: false,
        repeatable: true,
        sortOrder: 1,
      },
    ],
    sortOrder: 650,
  },
] as unknown as CataloguingFormField[]

const Harness = ({
  json,
  onChange,
}: {
  json: object
  onChange: (json: object) => void
}) => {
  const [values, dispatch] = useReducer(
    recordFormReducer,
    withFormFields(fromMarcJson(json), fields),
  )

  onChange(toMarcJson(values))

  return (
    <RecordFormEditor dispatch={dispatch} fields={fields} values={values} />
  )
}

function renderEditor(json: object = {}) {
  const onChange = vi.fn()

  render(
    <EuiProvider>
      <IntlProvider defaultLocale='pt-BR' locale='pt-BR'>
        <Harness json={json} onChange={onChange} />
      </IntlProvider>
    </EuiProvider>,
  )

  return () => onChange.mock.calls.at(-1)?.[0]
}

describe('RecordFormEditor', () => {
  it('shows the values of the record being edited', () => {
    renderEditor({ '245': [{ ind1: '1', a: ['Dom Casmurro'] }] })

    expect(screen.getByDisplayValue('Dom Casmurro')).toBeInTheDocument()
  })

  it('edits a subfield and serializes it with its indicator', async () => {
    const latestJson = renderEditor()

    await userEvent.type(
      screen.getByRole('textbox', { name: /título principal/i }),
      'Iracema',
    )

    expect(latestJson()).toEqual({ '245': [{ ind1: '0', a: ['Iracema'] }] })
  })

  it('repeats a repeatable datafield', async () => {
    const latestJson = renderEditor({ '650': [{ a: ['História'] }] })

    await userEvent.click(screen.getByRole('button', { name: 'Repetir campo' }))

    const inputs = screen.getAllByRole('textbox', { name: /assunto tópico/i })
    expect(inputs).toHaveLength(2)

    await userEvent.type(inputs[1], 'Brasil')

    expect(latestJson()).toEqual({
      '650': [{ a: ['História'] }, { a: ['Brasil'] }],
    })
  })

  it('filters fields by tag', async () => {
    renderEditor()

    await userEvent.type(
      screen.getByRole('searchbox', { name: 'Filtrar campos do formulário' }),
      '650',
    )

    expect(
      await screen.findAllByRole('textbox', { name: /assunto tópico/i }),
    ).toHaveLength(1)
    expect(
      screen.queryByRole('textbox', { name: /título principal/i }),
    ).not.toBeInTheDocument()
  })
})
