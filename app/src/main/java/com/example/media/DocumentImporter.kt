package com.example.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.util.zip.ZipInputStream

data class ImportedStoryDocument(
    val fileName: String,
    val text: String,
    val format: String
)

/**
 * Parses TXT, Fountain/screenplay (.fountain/.fdx), DOCX (word/document.xml),
 * and readable text streams from PDF documents.
 */
object DocumentImporter {

    suspend fun importFromUri(context: Context, uri: Uri): Result<ImportedStoryDocument> =
        withContext(Dispatchers.IO) {
            try {
                val fileName = resolveFileName(context, uri)
                val ext = fileName.substringAfterLast('.', "").lowercase()
                val stream = context.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(IllegalStateException("Cannot open selected document."))

                val text = stream.use { input ->
                    when (ext) {
                        "docx" -> extractDocxText(input)
                        "fdx" -> extractFdxText(input)
                        "pdf" -> extractPdfText(input)
                        else -> input.bufferedReader(Charsets.UTF_8).readText()
                    }
                }.trim()

                if (text.isBlank()) {
                    Result.failure(
                        IllegalStateException(
                            "No extractable text found in $fileName. If this is a scanned image PDF, paste the story text or export as TXT/DOCX."
                        )
                    )
                } else {
                    Result.success(
                        ImportedStoryDocument(
                            fileName = fileName,
                            text = text,
                            format = ext.ifBlank { "txt" }.uppercase()
                        )
                    )
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun extractDocxText(input: InputStream): String {
        val sb = StringBuilder()
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val parser = Xml.newPullParser()
                    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    parser.setInput(zip, "UTF-8")
                    var event = parser.eventType
                    while (event != XmlPullParser.END_DOCUMENT) {
                        when (event) {
                            XmlPullParser.TEXT -> sb.append(parser.text)
                            XmlPullParser.END_TAG -> {
                                val tag = parser.name
                                if (tag == "p" || tag == "w:p" || tag == "br" || tag == "w:br") {
                                    sb.append('\n')
                                }
                            }
                        }
                        event = parser.next()
                    }
                    break
                }
                entry = zip.nextEntry
            }
        }
        return sb.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    fun extractFdxText(input: InputStream): String {
        val sb = StringBuilder()
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var inText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> if (parser.name == "Text") inText = true
                XmlPullParser.TEXT -> if (inText) sb.append(parser.text)
                XmlPullParser.END_TAG -> {
                    if (parser.name == "Text") inText = false
                    if (parser.name == "Paragraph") sb.append('\n')
                }
            }
            event = parser.next()
        }
        return sb.toString().trim()
    }

    fun extractPdfText(input: InputStream): String {
        // Extract literal text runs inside PDF content streams (Tj / TJ operators)
        val bytes = input.readBytes()
        val raw = String(bytes, Charsets.ISO_8859_1)
        val matches = Regex("\\(([^()\\\\]{2,})\\)\\s*Tj").findAll(raw)
        val extracted = matches.map { it.groupValues[1] }
            .filter { token -> token.any { it.isLetterOrDigit() } }
            .joinToString(" ")
        return extracted.replace(Regex("\\s{2,}"), " ").trim()
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return it.getString(idx)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "story.txt"
    }
}
