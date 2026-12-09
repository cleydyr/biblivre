import { createContext } from 'react'

/**
 * Lets the editor flag a missing title proper (245 $a) on its input without
 * threading props through every memoized field.
 */
export type TitleValidation = {
  /** Show the "title required" error once a save was attempted without one. */
  showError: boolean
  /** Id given to the title input so the editor can focus it. */
  inputId?: string
}

export const TitleValidationContext = createContext<TitleValidation>({
  showError: false,
})
