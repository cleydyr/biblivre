import enUS from './catalogues/en-US.json'
import es from './catalogues/es.json'
import esEuiLabels from './catalogues/eui.es.json'
import ptBREuiLabels from './catalogues/eui.pt-BR.json'

export const DEFAULT_LANGUAGE = 'pt-BR'

type Catalogue = {
  /**
   * Translations of the app's own messages, by id. Undefined for Portuguese,
   * whose text is the `defaultMessage` in the source code.
   */
  messages: Record<string, string> | undefined
  /**
   * EUI's built-in labels, most of them read only by screen readers. Without
   * them assistive technology announces English text on a Portuguese page,
   * which eMAG does not allow.
   */
  euiLabels: Record<string, string>
  /** Name of the moment locale the date pickers use. */
  datePickerLocale: string
}

const CATALOGUES: Record<string, Catalogue> = {
  pt: {
    messages: undefined,
    euiLabels: ptBREuiLabels,
    datePickerLocale: 'pt-br',
  },
  en: {
    messages: enUS,
    // EUI's own text is already in English.
    euiLabels: {},
    datePickerLocale: 'en',
  },
  es: {
    messages: es,
    euiLabels: esEuiLabels,
    datePickerLocale: 'es',
  },
}

function getBaseLanguage(language: string): string {
  return language.split(/[-_]/)[0].toLowerCase()
}

/**
 * Whether the app itself is translated into a language. Regional variants
 * share a translation: es-MX uses the same text as es.
 */
export function isSupportedLanguage(language: string): boolean {
  return (
    Object.hasOwn(CATALOGUES, getBaseLanguage(language)) &&
    isValidLanguageTag(language)
  )
}

/** Libraries can name their languages freely, and Intl throws on a bad tag. */
function isValidLanguageTag(language: string): boolean {
  try {
    return Intl.getCanonicalLocales(language).length === 1
  } catch {
    return false
  }
}

/** The language to show the app in, given the one the session asked for. */
export function resolveLanguage(language: string | undefined): string {
  return language !== undefined && isSupportedLanguage(language)
    ? language
    : DEFAULT_LANGUAGE
}

export function getCatalogue(language: string): Catalogue {
  return CATALOGUES[getBaseLanguage(resolveLanguage(language))]
}

/**
 * Locale to format dates with. Biblivre writes the day first in every language,
 * American English included: the date pickers and the classic interface do so,
 * and 03/04 must not mean two different days on the same page.
 */
export function getDateLocale(language: string): string {
  return language === 'en-US' ? 'en-GB' : language
}
