export const CATALOGING_HOLDING_MODULE = 'cataloging.holding'

export const HOLDING_ACTIONS = {
  LIST: 'list',
  SAVE: 'save',
  CONVERT: 'convert',
  DELETE: 'delete',
  CREATE_AUTOMATIC: 'create_automatic_holding',
} as const

/** Mirrors `biblivre.cataloging.enums.HoldingAvailability`. */
export const HOLDING_AVAILABILITIES = ['available', 'unavailable'] as const

/** Material type the server reads holdings with (`MaterialType.HOLDINGS`). */
export const HOLDING_MATERIAL_TYPE = 'holdings'
