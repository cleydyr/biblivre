import {
  EuiButtonEmpty,
  EuiHeaderSectionItemButton,
  EuiIcon,
  EuiLoadingSpinner,
  EuiPopover,
  EuiScreenReaderLive,
  EuiTitle,
  useGeneratedHtmlId,
} from '@elastic/eui'
import { useState } from 'react'
import { FormattedMessage, useIntl } from 'react-intl'

import {
  useSwitchLanguage,
  useTranslations,
} from '../api-helpers/translations/hooks'
import { isSupportedLanguage, resolveLanguage } from '../i18n/locales'
import { useToasts } from '../toasts/useToasts'

import type { FC } from 'react'

import type { Language } from '../generated-sources'

type LanguageChoice = {
  /** Languages both the server and this app are translated into. */
  languages: Language[]
  current: Language | undefined
}

function useLanguageChoice(): LanguageChoice {
  const { data: translations } = useTranslations()
  const languages = (translations?.languages ?? []).filter(({ code }) =>
    isSupportedLanguage(code),
  )
  const currentCode = resolveLanguage(translations?.language)

  return {
    languages,
    current: languages.find(({ code }) => code === currentCode),
  }
}

type LanguageListProps = LanguageChoice & {
  labelledBy: string
  onSwitched?: () => void
}

// Buttons instead of a select: on a closed select the arrow keys change the
// value, so a keyboard user would switch the whole page just by looking.
const LanguageList: FC<LanguageListProps> = ({
  languages,
  current,
  labelledBy,
  onSwitched,
}) => {
  const { formatMessage } = useIntl()
  const { showToast } = useToasts()
  const { mutate: switchLanguage, isPending, variables } = useSwitchLanguage()

  const handleClick = (code: string) => {
    if (isPending) {
      return
    }

    if (code === current?.code) {
      onSwitched?.()
      return
    }

    switchLanguage(code, {
      onSuccess: onSwitched,
      onError: () =>
        showToast({
          id: `language-error-${Date.now()}`,
          title: formatMessage({
            defaultMessage: 'Não foi possível mudar o idioma',
            id: 'app.language.error',
          }),
          color: 'danger',
          iconType: 'error',
        }),
    })
  }

  return (
    <ul aria-labelledby={labelledBy}>
      {languages.map(({ code, name }) => (
        <li key={code}>
          <EuiButtonEmpty
            aria-current={code === current?.code ? 'true' : undefined}
            flush='left'
            iconType={code === current?.code ? 'check' : 'empty'}
            lang={code}
            size='s'
            onClick={() => handleClick(code)}
          >
            {name}
          </EuiButtonEmpty>
          {/* The button's own loading state disables it and loses the focus. */}
          {isPending && variables === code ? (
            <EuiLoadingSpinner aria-hidden size='s' />
          ) : null}
        </li>
      ))}
    </ul>
  )
}

const LanguageTitle: FC<{ id: string }> = ({ id }) => (
  <EuiTitle size='xxxs'>
    <p id={id}>
      <FormattedMessage defaultMessage='Idioma' id='app.language.title' />
    </p>
  </EuiTitle>
)

/** The languages listed in place, for the menu of small screens. */
export const InlineLanguageSelector: FC = () => {
  const titleId = useGeneratedHtmlId({ prefix: 'languageTitle' })
  const choice = useLanguageChoice()

  if (choice.languages.length < 2) {
    return null
  }

  return (
    <div>
      <LanguageTitle id={titleId} />
      <LanguageList {...choice} labelledBy={titleId} />
    </div>
  )
}

/** A header button that opens the list of languages. */
export const LanguageSelector: FC = () => {
  const { formatMessage } = useIntl()
  const [isOpen, setIsOpen] = useState(false)
  const popoverId = useGeneratedHtmlId({ prefix: 'languagePopover' })
  const titleId = useGeneratedHtmlId({ prefix: 'languageTitle' })
  const choice = useLanguageChoice()

  if (choice.languages.length < 2) {
    return null
  }

  const label = formatMessage(
    { defaultMessage: 'Idioma: {language}', id: 'app.language.button' },
    { language: choice.current?.name ?? '' },
  )

  return (
    <EuiPopover
      repositionOnScroll
      anchorPosition='downRight'
      aria-labelledby={titleId}
      button={
        <EuiHeaderSectionItemButton
          aria-controls={popoverId}
          aria-expanded={isOpen}
          aria-haspopup='true'
          aria-label={label}
          title={label}
          onClick={() => setIsOpen((open) => !open)}
        >
          <EuiIcon aria-hidden type='globe' />
        </EuiHeaderSectionItemButton>
      }
      closePopover={() => setIsOpen(false)}
      id={popoverId}
      isOpen={isOpen}
      panelPaddingSize='m'
    >
      <LanguageTitle id={titleId} />
      <LanguageList
        {...choice}
        labelledBy={titleId}
        onSwitched={() => setIsOpen(false)}
      />
    </EuiPopover>
  )
}

/** Tells screen readers, in the new language, that the page has changed. */
export const LanguageAnnouncement: FC = () => {
  const { current } = useLanguageChoice()
  const [previousCode, setPreviousCode] = useState(current?.code)
  const [hasSwitched, setHasSwitched] = useState(false)

  if (current !== undefined && current.code !== previousCode) {
    setPreviousCode(current.code)
    setHasSwitched(previousCode !== undefined)
  }

  return (
    <EuiScreenReaderLive>
      {hasSwitched && current ? (
        <FormattedMessage
          defaultMessage='Página em {language}'
          id='app.language.announcement'
          values={{ language: current.name }}
        />
      ) : null}
    </EuiScreenReaderLive>
  )
}
