import type { CataloguingFormField } from '../../cataloguing-form-fields/types'

/**
 * Sections of the cataloguing form, in the order a cataloguer describes an
 * item: title and authorship first, then edition and publication, physical
 * description, numbers and classification, subjects, notes and the rest.
 * They follow the MARC 21 tag blocks, so customised form definitions with
 * other tags still land in a sensible section.
 */
export type FormSectionId =
  | 'title'
  | 'publication'
  | 'description'
  | 'numbers'
  | 'subjects'
  | 'notes'
  | 'other'

export const FORM_SECTION_ORDER: FormSectionId[] = [
  'title',
  'publication',
  'description',
  'numbers',
  'subjects',
  'notes',
  'other',
]

/**
 * Fields a cataloguer fills in for most items. They start expanded; the
 * others start collapsed unless they already have a value.
 */
export const CORE_TAGS: ReadonlySet<string> = new Set([
  '020',
  '022',
  '082',
  '090',
  '100',
  '245',
  '250',
  '260',
  '300',
  '650',
])

/** The tag and subfield every record must have: the title proper. */
export const REQUIRED_TITLE = { tag: '245', code: 'a' } as const

export function getFormSection(tag: string): FormSectionId {
  const block = tag.charAt(0)
  const number = Number(tag)

  switch (block) {
    case '0':
      return 'numbers'
    case '1':
      return 'title'
    case '2':
      return number < 250 ? 'title' : 'publication'
    case '3':
    case '4':
      return 'description'
    case '5':
      return 'notes'
    case '6':
      return 'subjects'
    default:
      return 'other'
  }
}

export type FormSection = {
  id: FormSectionId
  fields: CataloguingFormField[]
}

/**
 * Groups fields into sections. Within a section, fields in `filledFirst`
 * come first, then the core fields, then the rest, so the fields that start
 * expanded sit together above the collapsed ones. Each group keeps form
 * order. Sections without fields are left out.
 */
export function groupIntoSections(
  fields: CataloguingFormField[],
  filledFirst: ReadonlySet<string> = new Set(),
): FormSection[] {
  return FORM_SECTION_ORDER.flatMap((id) => {
    const sectionFields = fields.filter(
      (field) => getFormSection(field.datafield) === id,
    )

    if (sectionFields.length === 0) {
      return []
    }

    const rank = (field: CataloguingFormField) => {
      if (filledFirst.has(field.datafield)) {
        return 0
      }

      return isCoreField(field) ? 1 : 2
    }

    // Array.prototype.sort is stable, so form order holds within a rank.
    return [
      { id, fields: [...sectionFields].sort((a, b) => rank(a) - rank(b)) },
    ]
  })
}

export function isCoreField(field: CataloguingFormField): boolean {
  return CORE_TAGS.has(field.datafield) && !field.collapsed
}
