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
  {
    material_type: ['book'],
    datafield: '013',
    collapsed: false,
    repeatable: false,
    subfields: [
      {
        subfield: 'a',
        datafield: '013',
        autocomplete_type: 'disabled',
        collapsed: false,
        repeatable: false,
        sortOrder: 1,
      },
    ],
    sortOrder: 13,
  },
] as unknown as CataloguingFormField[]

/** The header button that expands or collapses a field. */
const fieldToggle = (name: RegExp) =>
  screen
    .getAllByRole('button', { name })
    .find((button) => button.hasAttribute('aria-expanded'))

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

    await userEvent.click(
      screen.getByRole('button', { name: /repetir o campo assunto tópico/i }),
    )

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

  it('groups fields into cataloguing sections, title first', () => {
    renderEditor()

    expect(
      screen.getAllByRole('heading', { level: 3 }).map((h) => h.textContent),
    ).toEqual(['Título e autoria', 'Números e classificação', 'Assuntos'])
  })

  it('opens core fields and collapses the others until they have values', () => {
    renderEditor()

    expect(fieldToggle(/título \(245\)/i)).toHaveAttribute(
      'aria-expanded',
      'true',
    )
    expect(fieldToggle(/controle de patentes/i)).toHaveAttribute(
      'aria-expanded',
      'false',
    )
  })

  it('opens a non-core field that already has a value', () => {
    renderEditor({ '013': [{ a: ['BR123'] }] })

    expect(fieldToggle(/controle de patentes/i)).toHaveAttribute(
      'aria-expanded',
      'true',
    )
  })

  it('opens every field that matches the filter', async () => {
    renderEditor()

    await userEvent.type(
      screen.getByRole('searchbox', { name: 'Filtrar campos do formulário' }),
      '013',
    )

    await screen.findByRole('heading', { name: 'Números e classificação' })
    expect(fieldToggle(/controle de patentes/i)).toHaveAttribute(
      'aria-expanded',
      'true',
    )
  })

  it('marks the title proper as required', () => {
    renderEditor()

    expect(
      screen.getByRole('textbox', { name: /título principal/i }),
    ).toBeRequired()
  })
})
