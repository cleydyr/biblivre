import { EuiContext } from '@elastic/eui'
import { useLayoutEffect, useMemo } from 'react'
import { IntlProvider } from 'react-intl'

import { useTranslations } from '../api-helpers/translations/hooks'
import { LegacyTranslatorContext } from '../legacy_translations/context'
import { createLegacyTranslator } from '../legacy_translations/lib'

import { applyLibraryLabels } from './libraryLabels'
import { DEFAULT_LANGUAGE, getCatalogue, resolveLanguage } from './locales'

import type { ComponentProps, FC, ReactNode } from 'react'

const NO_LABELS = { labels: {}, customized: [] }

type Props = {
  /** The Portuguese text of every message, extracted from the source code. */
  defaultMessages: Record<string, string>
  children: ReactNode
}

/**
 * Shows the app in the language of the session, with the wording of the current
 * library. Without the server's answer the app keeps the language the page was
 * served in, and its own wording.
 */
const LanguageProvider: FC<Props> = ({ defaultMessages, children }) => {
  const { data: translations } = useTranslations()

  // The server sets the page language before the first answer arrives.
  const language = resolveLanguage(
    translations?.language ?? document.documentElement.lang,
  )

  const { messages, euiI18n } = useMemo(() => {
    const catalogue = getCatalogue(language)

    return {
      messages: applyLibraryLabels(
        { ...defaultMessages, ...catalogue.messages },
        translations ?? NO_LABELS,
      ),
      euiI18n: { locale: language, mapping: catalogue.euiLabels },
    }
  }, [defaultMessages, language, translations])

  const legacyTranslator = useMemo(
    () => createLegacyTranslator(translations?.labels),
    [translations],
  )

  // Screen readers choose their voice and pronunciation from this attribute.
  // It names the language of the text on screen, so it changes along with it.
  useLayoutEffect(() => {
    document.documentElement.lang = language
  }, [language])

  return (
    <IntlProvider
      defaultLocale={DEFAULT_LANGUAGE}
      locale={language}
      // Strings and parsed messages can be mixed; the type only allows one.
      messages={messages as ComponentProps<typeof IntlProvider>['messages']}
    >
      <EuiContext i18n={euiI18n}>
        <LegacyTranslatorContext.Provider value={legacyTranslator}>
          {children}
        </LegacyTranslatorContext.Provider>
      </EuiContext>
    </IntlProvider>
  )
}

export default LanguageProvider
