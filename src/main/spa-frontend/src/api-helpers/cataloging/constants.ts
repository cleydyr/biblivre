export const CATALOGING_BIBLIOGRAPHIC_MODULE = 'cataloging.bibliographic'

export const ACTIONS = {
  SAVE: 'save',
  CONVERT: 'convert',
  VALIDATE: 'validate',
  DELETE: 'delete',
  MOVE_RECORDS: 'move_records',
  ITEM_COUNT: 'item_count',
} as const

/** Mirrors `biblivre.cataloging.enums.RecordDatabase`. */
export const RECORD_DATABASES = ['main', 'work', 'private', 'trash'] as const

/** `id` sent to `save`/`convert` for a record that does not exist yet. */
export const NEW_RECORD_ID = 0
