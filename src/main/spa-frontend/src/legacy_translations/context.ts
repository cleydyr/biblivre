import { createContext, useContext } from 'react'

import { createLegacyTranslator } from './lib'

import type { LegacyTranslator } from './lib'

export const LegacyTranslatorContext = createContext<LegacyTranslator>(
  createLegacyTranslator(),
)

/** Labels shared with the classic interface, as the current library words them. */
export function useLegacyTranslator(): LegacyTranslator {
  return useContext(LegacyTranslatorContext)
}
