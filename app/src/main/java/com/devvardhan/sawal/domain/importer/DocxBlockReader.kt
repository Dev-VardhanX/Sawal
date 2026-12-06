package com.devvardhan.sawal.domain.importer

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory

class ImportFileTooLargeException : Exception("Import file exceeds 10 MB limit")

class InvalidImportFileException(message: String) : Exception(message)

/**
 * Pure Kotlin `.docx` reader (no Apache POI) that unzips `word/document.xml` and emits
 * neutral [ImportBlock] items capturing text runs with bold/underline/highlight/color flags,
 * Word auto-numbering (`w:numPr`), simple tables, and embedded image count.
 */
object DocxBlockReader {

    private const val MAX_DOCUMENT_XML_BYTES = 25L * 1024L * 1024L

    fun read(
        inputStream: InputStream,
        knownFileSizeBytes: Long? = null,
    ): DocumentReadResult {
        if (knownFileSizeBytes != null && knownFileSizeBytes > ImportLimits.MAX_FILE_BYTES) {
            throw ImportFileTooLargeException()
        }

        val zipBytes = readBounded(inputStream, ImportLimits.MAX_FILE_BYTES)
        val documentXmlBytes = extractEntry(zipBytes, "word/document.xml")
            ?: throw InvalidImportFileException("Missing word/document.xml in archive")

        val docBuilder = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }.newDocumentBuilder()

        val document = ByteArrayInputStream(documentXmlBytes).use { docBuilder.parse(it) }
        val body = findFirstChildByLocalName(document.documentElement, "body")
            ?: return DocumentReadResult(blocks = emptyList())

        val blocks = mutableListOf<ImportBlock>()
        var imagesSkipped = 0

        val children = body.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            val elem = child as Element
            when (elem.localName) {
                "p" -> {
                    imagesSkipped += countEmbeddedImages(elem)
                    parseParagraph(elem)?.let { blocks += it }
                }
                "tbl" -> {
                    imagesSkipped += countEmbeddedImages(elem)
                    blocks += parseTable(elem)
                }
            }
        }

        return DocumentReadResult(
            blocks = blocks,
            imagesSkipped = imagesSkipped,
        )
    }

    private fun readBounded(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw ImportFileTooLargeException()
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun extractEntry(zipBytes: ByteArray, entryName: String): ByteArray? {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.equals(entryName, ignoreCase = true)) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = zis.read(buf)
                        if (read == -1) break
                        total += read
                        if (total > MAX_DOCUMENT_XML_BYTES) {
                            throw ImportFileTooLargeException()
                        }
                        out.write(buf, 0, read)
                    }
                    return out.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return null
    }

    private fun parseParagraph(pElem: Element): ImportBlock.Paragraph? {
        val pPr = findFirstChildByLocalName(pElem, "pPr")
        var listLevel: Int? = null
        var listId: String? = null
        var paragraphHighlighted = false

        if (pPr != null) {
            val numPr = findFirstChildByLocalName(pPr, "numPr")
            if (numPr != null) {
                val numId = findFirstChildByLocalName(numPr, "numId")?.let { attrByLocalName(it, "val") }
                if (numId != null && numId != "0") {
                    listId = numId
                    listLevel = findFirstChildByLocalName(numPr, "ilvl")
                        ?.let { attrByLocalName(it, "val")?.toIntOrNull() }
                        ?: 0
                }
            }
            val pShd = findFirstChildByLocalName(pPr, "shd")
            if (pShd != null) {
                val fill = attrByLocalName(pShd, "fill")?.lowercase().orEmpty()
                if (fill.isNotEmpty() && fill != "auto" && fill != "ffffff") {
                    paragraphHighlighted = true
                }
            }
        }

        val runs = mutableListOf<InlineRun>()
        collectRuns(pElem, runs, paragraphHighlighted)

        val fullText = buildString {
            runs.forEach { append(it.text) }
        }
            .replace('\u00A0', ' ')
            .replace("\u200B", "")
            .trim()

        if (fullText.isEmpty()) return null
        return ImportBlock.Paragraph(
            text = fullText,
            runs = runs,
            listLevel = listLevel,
            listId = listId,
        )
    }

    private fun collectRuns(
        container: Element,
        out: MutableList<InlineRun>,
        paragraphHighlighted: Boolean,
    ) {
        val children = container.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            val elem = child as Element
            when (elem.localName) {
                "r" -> parseRun(elem, paragraphHighlighted)?.let { out += it }
                "hyperlink", "ins", "smartTag", "sdtContent", "sdt" ->
                    collectRuns(elem, out, paragraphHighlighted)
            }
        }
    }

    private fun parseRun(rElem: Element, paragraphHighlighted: Boolean): InlineRun? {
        val rPr = findFirstChildByLocalName(rElem, "rPr")
        var isBold = false
        var isUnderline = false
        var isHighlighted = paragraphHighlighted
        var isColored = false

        if (rPr != null) {
            findFirstChildByLocalName(rPr, "b")?.let { b ->
                val v = attrByLocalName(b, "val")?.lowercase()
                if (v != "false" && v != "0") isBold = true
            }
            findFirstChildByLocalName(rPr, "u")?.let { u ->
                val v = attrByLocalName(u, "val")?.lowercase()
                if (v != "none" && v != "false" && v != "0") isUnderline = true
            }
            findFirstChildByLocalName(rPr, "highlight")?.let { hl ->
                val v = attrByLocalName(hl, "val")?.lowercase()
                if (v != null && v != "none") isHighlighted = true
            }
            findFirstChildByLocalName(rPr, "shd")?.let { shd ->
                val fill = attrByLocalName(shd, "fill")?.lowercase().orEmpty()
                if (fill.isNotEmpty() && fill != "auto" && fill != "ffffff") {
                    isHighlighted = true
                }
            }
            findFirstChildByLocalName(rPr, "color")?.let { col ->
                val v = attrByLocalName(col, "val")?.lowercase().orEmpty()
                if (v.isNotEmpty() && v != "auto" && v != "000000" && v != "000001") {
                    isColored = true
                }
            }
        }

        val textBuilder = StringBuilder()
        val children = rElem.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            val elem = child as Element
            when (elem.localName) {
                "t", "delText" -> textBuilder.append(elem.textContent.orEmpty())
                "tab" -> textBuilder.append('\t')
                "br", "cr" -> textBuilder.append('\n')
            }
        }
        val text = textBuilder.toString()
        if (text.isEmpty()) return null
        return InlineRun(
            text = text,
            isBold = isBold,
            isUnderline = isUnderline,
            isHighlighted = isHighlighted,
            isColored = isColored,
        )
    }

    private fun parseTable(tblElem: Element): List<ImportBlock.TableRow> {
        val rows = mutableListOf<ImportBlock.TableRow>()
        val children = tblElem.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            val rowElem = child as Element
            if (rowElem.localName != "tr") continue
            val cells = mutableListOf<TableCell>()
            val cellNodes = rowElem.childNodes
            for (j in 0 until cellNodes.length) {
                val cellNode = cellNodes.item(j)
                if (cellNode.nodeType != Node.ELEMENT_NODE) continue
                val cellElem = cellNode as Element
                if (cellElem.localName != "tc") continue
                val cellParagraphs = mutableListOf<ImportBlock.Paragraph>()
                val pNodes = cellElem.childNodes
                for (k in 0 until pNodes.length) {
                    val pNode = pNodes.item(k)
                    if (pNode.nodeType != Node.ELEMENT_NODE) continue
                    val pElem = pNode as Element
                    if (pElem.localName == "p") {
                        parseParagraph(pElem)?.let { cellParagraphs += it }
                    }
                }
                val cellText = cellParagraphs.joinToString("\n") { it.text }.trim()
                val hasHint = cellParagraphs.any { p -> p.runs.any { it.hasCorrectHint } }
                cells += TableCell(text = cellText, hasCorrectHint = hasHint)
            }
            if (cells.any { it.text.isNotBlank() }) {
                rows += ImportBlock.TableRow(cells)
            }
        }
        return rows
    }

    private fun countEmbeddedImages(root: Element): Int {
        var count = 0
        fun walk(node: Node) {
            val children = node.childNodes
            for (i in 0 until children.length) {
                val child = children.item(i)
                if (child.nodeType != Node.ELEMENT_NODE) continue
                val elem = child as Element
                when (elem.localName) {
                    "drawing", "pict" -> count++ // Count container once (avoids double-counting inner imagedata).
                    else -> walk(elem)
                }
            }
        }
        walk(root)
        return count
    }

    private fun findFirstChildByLocalName(parent: Element, localName: String): Element? {
        val children = parent.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType == Node.ELEMENT_NODE) {
                val elem = child as Element
                if (elem.localName == localName) return elem
            }
        }
        return null
    }

    private fun attrByLocalName(elem: Element, localName: String): String? {
        val attrs = elem.attributes
        for (i in 0 until attrs.length) {
            val attr = attrs.item(i)
            val name = attr.localName ?: attr.nodeName.substringAfter(':')
            if (name == localName) return attr.nodeValue
        }
        return null
    }
}
