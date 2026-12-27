package biblivre.core.utils;

import org.apache.commons.lang3.StringUtils;

/**
 * Scripts Biblivre writes for each library (see {@code JavascriptCache}) instead of shipping them
 * under {@code /static}.
 */
public final class GeneratedScripts {

    private static final String[] SUFFIXES = {".i18n.js", ".form.js", ".user_fields.js"};

    private GeneratedScripts() {}

    public static boolean isGenerated(String fileName) {
        return StringUtils.endsWithAny(fileName, SUFFIXES);
    }
}
