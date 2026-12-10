package com.kbzonzito.markdownvisor.core

/** Cómo se muestra un documento: renderizado como Markdown o tal cual como texto. */
enum class DocumentKind {
    MARKDOWN,
    PLAIN_TEXT;

    companion object {
        private val markdownExtensions = setOf("md", "markdown", "mdown", "mkd", "mkdn", "mdwn")
        private val markdownMimeTypes = setOf("text/markdown", "text/x-markdown")

        /**
         * Decide por la extensión y, si no la hay, por el MIME. La extensión manda porque muchos
         * gestores de archivos envían los `.md` como `text/plain` o `application/octet-stream`.
         */
        fun detect(fileName: String?, mimeType: String?): DocumentKind {
            val extension = fileName?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase()
            if (!extension.isNullOrEmpty()) {
                return if (extension in markdownExtensions) MARKDOWN else PLAIN_TEXT
            }
            val mime = mimeType?.substringBefore(';')?.trim()?.lowercase()
            return if (mime in markdownMimeTypes) MARKDOWN else PLAIN_TEXT
        }
    }
}
