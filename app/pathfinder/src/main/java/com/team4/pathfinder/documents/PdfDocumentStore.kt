package com.team4.pathfinder.documents

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class PdfPage(val number: Int, val text: String)
data class PdfDocumentInfo(val id: String, val name: String, val pages: Int, val importedAt: Long, val textChars: Int)
data class ImportedPdf(val info: PdfDocumentInfo, val pages: List<PdfPage>)

/** Stores learner-selected PDFs and extracted page text only in app-private storage. */
class PdfDocumentStore(private val context: Context) {
    private val root = File(context.filesDir, "learning_documents").apply { mkdirs() }

    init { PDFBoxResourceLoader.init(context.applicationContext) }

    fun list(): List<PdfDocumentInfo> = root.listFiles()?.mapNotNull { folder ->
        runCatching { readInfo(folder) }.getOrNull()
    }?.sortedByDescending { it.importedAt } ?: emptyList()

    fun import(uri: Uri): ImportedPdf {
        val originalName = queryName(uri).ifBlank { "Imported PDF" }
        val id = UUID.randomUUID().toString()
        val folder = File(root, id).apply { mkdirs() }
        val pdf = File(folder, "source.pdf")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(pdf).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_PDF_BYTES) { "PDF is larger than the 30 MB import limit." }
                        output.write(buffer, 0, count)
                    }
                }
            } ?: error("Could not open the selected PDF.")

            val pages = PDDocument.load(pdf).use { document ->
                require(!document.isEncrypted) { "Password-protected PDFs are not supported yet." }
                require(document.numberOfPages in 1..MAX_PAGES) { "PDF must contain between 1 and 500 pages." }
                val stripper = PDFTextStripper()
                (1..document.numberOfPages).map { page ->
                    stripper.startPage = page
                    stripper.endPage = page
                    PdfPage(page, stripper.getText(document).trim())
                }
            }
            val chars = pages.sumOf { it.text.length }
            require(chars > 0) { "No selectable text was found. This may be a scanned PDF; OCR support is planned." }
            require(chars <= MAX_TEXT_CHARS) { "Extracted text is larger than the 2 MB text limit." }
            val info = PdfDocumentInfo(id, originalName, pages.size, System.currentTimeMillis(), chars)
            writeRecord(folder, info, pages)
            return ImportedPdf(info, pages)
        } catch (error: Exception) {
            folder.deleteRecursively()
            throw error
        }
    }

    fun load(id: String): ImportedPdf {
        val folder = safeFolder(id)
        val info = readInfo(folder)
        val array = JSONArray(File(folder, "pages.json").readText())
        val pages = List(array.length()) { i ->
            val item = array.getJSONObject(i)
            PdfPage(item.getInt("number"), item.getString("text"))
        }
        return ImportedPdf(info, pages)
    }

    fun delete(id: String) { safeFolder(id).deleteRecursively() }

    private fun safeFolder(id: String): File {
        require(id.matches(Regex("[a-f0-9-]{36}"))) { "Invalid document ID." }
        return File(root, id).canonicalFile.also { require(it.parentFile == root.canonicalFile) }
    }

    private fun readInfo(folder: File): PdfDocumentInfo {
        val o = JSONObject(File(folder, "info.json").readText())
        return PdfDocumentInfo(o.getString("id"), o.getString("name"), o.getInt("pages"), o.getLong("importedAt"), o.getInt("textChars"))
    }

    private fun writeRecord(folder: File, info: PdfDocumentInfo, pages: List<PdfPage>) {
        val meta = JSONObject().put("id", info.id).put("name", info.name).put("pages", info.pages)
            .put("importedAt", info.importedAt).put("textChars", info.textChars)
        File(folder, "info.json").writeText(meta.toString())
        val data = JSONArray().apply { pages.forEach { put(JSONObject().put("number", it.number).put("text", it.text)) } }
        File(folder, "pages.json").writeText(data.toString())
    }

    private fun queryName(uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) ?: "" else ""
        } ?: ""
    }.getOrDefault("").take(120)

    companion object {
        const val MAX_PDF_BYTES = 30L * 1024 * 1024
        const val MAX_PAGES = 500
        const val MAX_TEXT_CHARS = 2 * 1024 * 1024
    }
}