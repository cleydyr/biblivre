import type { CatalogingMaterialType } from '../../api-helpers/cataloging/types'
import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

/** One occurrence of a datafield: its indicators and repeated subfield values. */
export type DatafieldOccurrence = {
  ind1?: string
  ind2?: string
  subfields: Record<string, string[]>
}

/**
 * Editable state of the cataloguing form. Every field of the form has at
 * least one (possibly empty) occurrence so it can be typed into; empty
 * occurrences are dropped again by {@link toMarcJson}. Fields outside the form
 * definition (and control fields) are kept as loaded so saving does not lose
 * them.
 */
export type RecordFormValues = {
  controlfields: Record<string, string>
  datafields: Record<string, DatafieldOccurrence[]>
}

/** MARC-in-JSON as read by `MarcUtils.jsonToRecord` on the server. */
export type FormMarcJson = Record<
  string,
  string | Array<Record<string, string | string[]>>
>

type Indicator = 'ind1' | 'ind2'

export type RecordFormAction =
  | { type: 'reset'; values: RecordFormValues }
  | {
      type: 'setSubfield'
      tag: string
      occurrence: number
      code: string
      index: number
      value: string
    }
  | { type: 'addSubfield'; tag: string; occurrence: number; code: string }
  | {
      type: 'removeSubfield'
      tag: string
      occurrence: number
      code: string
      index: number
    }
  | {
      type: 'setIndicator'
      tag: string
      occurrence: number
      indicator: Indicator
      value: string
    }
  | { type: 'addOccurrence'; field: CataloguingFormField }
  | {
      type: 'removeOccurrence'
      field: CataloguingFormField
      occurrence: number
    }

const CONTROLFIELD_TAG = /^00\d$/

export function isControlfieldTag(tag: string): boolean {
  return CONTROLFIELD_TAG.test(tag)
}

export function fromMarcJson(json: unknown): RecordFormValues {
  const values: RecordFormValues = { controlfields: {}, datafields: {} }

  if (json === null || typeof json !== 'object') {
    return values
  }

  for (const [tag, content] of Object.entries(json)) {
    if (isControlfieldTag(tag)) {
      if (typeof content === 'string') {
        values.controlfields[tag] = content
      }

      continue
    }

    if (!Array.isArray(content)) {
      continue
    }

    values.datafields[tag] = content.map((raw: unknown) => toOccurrence(raw))
  }

  return values
}

function toOccurrence(raw: unknown): DatafieldOccurrence {
  const occurrence: DatafieldOccurrence = { subfields: {} }

  if (raw === null || typeof raw !== 'object') {
    return occurrence
  }

  for (const [key, value] of Object.entries(raw)) {
    if (key === 'ind1' || key === 'ind2') {
      if (typeof value === 'string') {
        occurrence[key] = value
      }
    } else if (Array.isArray(value)) {
      occurrence.subfields[key] = value.map(String)
    } else if (typeof value === 'string') {
      occurrence.subfields[key] = [value]
    }
  }

  return occurrence
}

/**
 * Serializes the form the way the legacy form did: blank subfield values are
 * left out and occurrences without any subfield value are dropped.
 */
export function toMarcJson(values: RecordFormValues): FormMarcJson {
  const json: FormMarcJson = { ...values.controlfields }

  for (const [tag, occurrences] of Object.entries(values.datafields)) {
    const serialized = occurrences.flatMap((occurrence) => {
      const entry: Record<string, string | string[]> = {}

      for (const [code, subfieldValues] of Object.entries(
        occurrence.subfields,
      )) {
        const filled = subfieldValues.filter((value) => value.trim() !== '')

        if (filled.length > 0) {
          entry[code] = filled
        }
      }

      if (Object.keys(entry).length === 0) {
        return []
      }

      if (occurrence.ind1) {
        entry.ind1 = occurrence.ind1
      }

      if (occurrence.ind2) {
        entry.ind2 = occurrence.ind2
      }

      return [entry]
    })

    if (serialized.length > 0) {
      json[tag] = serialized
    }
  }

  return json
}

/** Form fields shown for a material type, in form order. */
export function getFormFieldsForMaterial(
  fields: CataloguingFormField[],
  materialType: CatalogingMaterialType,
): CataloguingFormField[] {
  return fields
    .filter((field) => (field.material_type as string[]).includes(materialType))
    .sort((a, b) => a.sortOrder - b.sortOrder)
}

/**
 * The material's fields plus any other form field that has values. Changing
 * the material type keeps values in fields the new type does not list, and
 * saving keeps them, so they must stay on screen rather than vanish.
 */
export function withFilledFields(
  materialFields: CataloguingFormField[],
  allFields: CataloguingFormField[],
  values: RecordFormValues,
): CataloguingFormField[] {
  const shown = new Set(materialFields.map((field) => field.datafield))
  const filled = allFields.filter(
    (field) =>
      !shown.has(field.datafield) &&
      (values.datafields[field.datafield] ?? []).some(hasValues),
  )

  if (filled.length === 0) {
    return materialFields
  }

  return [...materialFields, ...filled].sort(
    (a, b) => a.sortOrder - b.sortOrder,
  )
}

export function getIndicatorOptions(
  field: CataloguingFormField,
  indicator: Indicator,
): string[] | undefined {
  const options =
    indicator === 'ind1'
      ? (field as { indicator1?: string[] }).indicator1
      : (field as { indicator2?: string[] }).indicator2

  return options && options.length > 0 ? options : undefined
}

/** An empty occurrence with each indicator set to its first option. */
export function emptyOccurrence(
  field: CataloguingFormField,
): DatafieldOccurrence {
  const occurrence: DatafieldOccurrence = { subfields: {} }

  for (const indicator of ['ind1', 'ind2'] as const) {
    const options = getIndicatorOptions(field, indicator)

    if (options) {
      occurrence[indicator] = options[0]
    }
  }

  return occurrence
}

/** Gives every form field without occurrences an empty one to type into. */
export function withFormFields(
  values: RecordFormValues,
  fields: CataloguingFormField[],
): RecordFormValues {
  const datafields = { ...values.datafields }

  for (const field of fields) {
    if (
      !(field.datafield in datafields) ||
      !datafields[field.datafield].length
    ) {
      datafields[field.datafield] = [emptyOccurrence(field)]
    }
  }

  return { ...values, datafields }
}

export function hasValues(occurrence: DatafieldOccurrence): boolean {
  return Object.values(occurrence.subfields).some((values) =>
    values.some((value) => value.trim() !== ''),
  )
}

function updateOccurrence(
  values: RecordFormValues,
  tag: string,
  index: number,
  update: (occurrence: DatafieldOccurrence) => DatafieldOccurrence,
): RecordFormValues {
  const occurrences = values.datafields[tag] ?? []

  return {
    ...values,
    datafields: {
      ...values.datafields,
      [tag]: occurrences.map((occurrence, i) =>
        i === index ? update(occurrence) : occurrence,
      ),
    },
  }
}

function updateSubfield(
  occurrence: DatafieldOccurrence,
  code: string,
  update: (values: string[]) => string[],
): DatafieldOccurrence {
  return {
    ...occurrence,
    subfields: {
      ...occurrence.subfields,
      [code]: update(occurrence.subfields[code] ?? ['']),
    },
  }
}

export function recordFormReducer(
  values: RecordFormValues,
  action: RecordFormAction,
): RecordFormValues {
  switch (action.type) {
    case 'reset':
      return action.values

    case 'setSubfield':
      return updateOccurrence(values, action.tag, action.occurrence, (occ) =>
        updateSubfield(occ, action.code, (subfieldValues) => {
          const next = [...subfieldValues]
          next[action.index] = action.value

          return next
        }),
      )

    case 'addSubfield':
      return updateOccurrence(values, action.tag, action.occurrence, (occ) =>
        updateSubfield(occ, action.code, (subfieldValues) => [
          ...subfieldValues,
          '',
        ]),
      )

    case 'removeSubfield':
      return updateOccurrence(values, action.tag, action.occurrence, (occ) =>
        updateSubfield(occ, action.code, (subfieldValues) => {
          const next = subfieldValues.filter((_, i) => i !== action.index)

          return next.length > 0 ? next : ['']
        }),
      )

    case 'setIndicator':
      return updateOccurrence(values, action.tag, action.occurrence, (occ) => ({
        ...occ,
        [action.indicator]: action.value,
      }))

    case 'addOccurrence': {
      const tag = action.field.datafield

      return {
        ...values,
        datafields: {
          ...values.datafields,
          [tag]: [
            ...(values.datafields[tag] ?? []),
            emptyOccurrence(action.field),
          ],
        },
      }
    }

    case 'removeOccurrence': {
      const tag = action.field.datafield
      const remaining = (values.datafields[tag] ?? []).filter(
        (_, i) => i !== action.occurrence,
      )

      return {
        ...values,
        datafields: {
          ...values.datafields,
          [tag]:
            remaining.length > 0 ? remaining : [emptyOccurrence(action.field)],
        },
      }
    }
  }
}

/** Whether the form has a title proper (245 $a), which every record needs. */
export function hasTitle(values: RecordFormValues): boolean {
  const titles = '245' in values.datafields ? values.datafields['245'] : []

  return titles.some(
    (occurrence) =>
      'a' in occurrence.subfields &&
      occurrence.subfields.a.some((value) => value.trim() !== ''),
  )
}

/**
 * Whether human-readable MARC has a title proper: a 245 line with a
 * non-blank $a, whichever splitter (| or $) separates its subfields.
 */
export function marcHasTitle(marc: string): boolean {
  return marc
    .split(/\r?\n/)
    .filter((line) => line.startsWith('245'))
    .some((line) =>
      line
        .split(/[|$]/)
        // The first chunk is the tag and indicators.
        .slice(1)
        .some(
          (subfield) =>
            subfield.startsWith('a') && subfield.slice(1).trim() !== '',
        ),
    )
}
