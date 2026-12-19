package com.tabungan.app

import uniffi.tabungan_core.Category
import uniffi.tabungan_core.Transaction
import uniffi.tabungan_core.Wallet
import java.io.OutputStream
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generator .xlsx ringan tanpa library eksternal (ZIP + OpenXML).
 * Sheet 1 "Ringkasan": total & rincian pengeluaran per kategori.
 * Sheet 2 "Transaksi": semua transaksi (header beku, filter, format angka & tanggal).
 */
object XlsxExporter {

    const val MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    // Indeks style di styles.xml (cellXfs)
    private const val S_DEFAULT = 0
    private const val S_HEADER = 1
    private const val S_NUMBER = 2
    private const val S_DATE = 3
    private const val S_BOLD = 4
    private const val S_BOLD_NUMBER = 5

    fun writeTransactions(
        out: OutputStream,
        transactions: List<Transaction>,
        wallets: List<Wallet>,
        categories: List<Category>
    ) {
        val sorted = transactions.sortedByDescending { it.transactionDate }
        ZipOutputStream(out.buffered()).use { zip ->
            zip.put("[Content_Types].xml", CONTENT_TYPES)
            zip.put("_rels/.rels", ROOT_RELS)
            zip.put("xl/workbook.xml", WORKBOOK)
            zip.put("xl/_rels/workbook.xml.rels", WORKBOOK_RELS)
            zip.put("xl/styles.xml", STYLES)
            zip.put("xl/worksheets/sheet1.xml", buildSummarySheet(sorted, categories))
            zip.put("xl/worksheets/sheet2.xml", buildTransactionsSheet(sorted, wallets, categories))
        }
    }

    // ---------------------------------------------------------------- sheets

    private fun buildSummarySheet(txs: List<Transaction>, categories: List<Category>): String {
        val categoryMap = categories.associateBy { it.id }
        val income = txs.filter { it.kind == "income" }.sumOf { it.amount }
        val expense = txs.filter { it.kind == "expense" }.sumOf { it.amount }
        val adminFee = txs.sumOf { it.adminFee }

        val rows = StringBuilder()
        var r = 1

        fun row(vararg cells: String) {
            rows.append("<row r=\"$r\">").append(cells.joinToString("")).append("</row>")
            r++
        }

        row(str("A$r", "Ringkasan Transaksi", S_BOLD))
        r++ // baris kosong
        row(str("A$r", "Keterangan", S_HEADER), str("B$r", "Nilai (Rp)", S_HEADER))
        row(str("A$r", "Total Pemasukan"), num("B$r", income, S_NUMBER))
        row(str("A$r", "Total Pengeluaran"), num("B$r", expense, S_NUMBER))
        row(str("A$r", "Total Biaya Admin"), num("B$r", adminFee, S_NUMBER))
        row(
            str("A$r", "Selisih (Pemasukan - Pengeluaran - Admin)", S_BOLD),
            num("B$r", income - expense - adminFee, S_BOLD_NUMBER)
        )
        row(str("A$r", "Jumlah Transaksi"), num("B$r", txs.size.toLong(), S_NUMBER))
        r++ // baris kosong

        row(str("A$r", "Pengeluaran per Kategori", S_BOLD))
        row(str("A$r", "Kategori", S_HEADER), str("B$r", "Total (Rp)", S_HEADER))
        txs.filter { it.kind == "expense" }
            .groupBy { it.categoryId?.let { id -> categoryMap[id]?.name } ?: "Tanpa Kategori" }
            .map { (name, list) -> name to list.sumOf { it.amount } }
            .sortedByDescending { it.second }
            .forEach { (name, total) ->
                row(str("A$r", name), num("B$r", total, S_NUMBER))
            }

        return worksheet(
            cols = "<cols><col min=\"1\" max=\"1\" width=\"42\" customWidth=\"1\"/>" +
                "<col min=\"2\" max=\"2\" width=\"20\" customWidth=\"1\"/></cols>",
            sheetData = rows.toString(),
            frozenHeader = false,
            autoFilterRef = null
        )
    }

    private fun buildTransactionsSheet(
        txs: List<Transaction>,
        wallets: List<Wallet>,
        categories: List<Category>
    ): String {
        val walletMap = wallets.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }
        val tzOffsetMs = { ms: Long -> TimeZone.getDefault().getOffset(ms) }

        val headers = listOf(
            "Tanggal", "Jenis", "Nominal", "Biaya Admin",
            "Dompet Asal", "Dompet Tujuan", "Kategori", "Catatan"
        )
        val cols = "A".."H"
        val sb = StringBuilder()

        // Header
        sb.append("<row r=\"1\">")
        headers.forEachIndexed { i, h -> sb.append(str("${'A' + i}1", h, S_HEADER)) }
        sb.append("</row>")

        // Data
        txs.forEachIndexed { index, tx ->
            val r = index + 2
            val ms = tx.transactionDate * 1000L
            // Serial tanggal Excel (hari sejak 1899-12-30) dengan zona waktu lokal
            val serial = (ms + tzOffsetMs(ms)) / 86_400_000.0 + 25569.0
            val kind = when (tx.kind) {
                "income" -> "Pemasukan"
                "expense" -> "Pengeluaran"
                else -> "Transfer"
            }
            val from = walletMap[tx.walletId]?.name ?: "Dompet #${tx.walletId}"
            val to = tx.toWalletId?.let { walletMap[it]?.name ?: "Dompet #$it" }.orEmpty()
            val cat = tx.categoryId?.let { categoryMap[it]?.name }.orEmpty()
            val note = tx.note.orEmpty()

            sb.append("<row r=\"$r\">")
            sb.append("<c r=\"A$r\" s=\"$S_DATE\"><v>$serial</v></c>")
            sb.append(str("B$r", kind))
            sb.append(num("C$r", tx.amount.toLong(), S_NUMBER))
            sb.append(num("D$r", tx.adminFee.toLong(), S_NUMBER))
            sb.append(str("E$r", from))
            sb.append(str("F$r", to))
            sb.append(str("G$r", cat))
            sb.append(str("H$r", note))
            sb.append("</row>")
        }

        val widths = listOf(13, 13, 16, 14, 20, 20, 20, 36)
        val colsXml = widths.mapIndexed { i, w ->
            "<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>"
        }.joinToString("", "<cols>", "</cols>")

        val lastRow = maxOf(txs.size + 1, 1)
        return worksheet(
            cols = colsXml,
            sheetData = sb.toString(),
            frozenHeader = true,
            autoFilterRef = "A1:H$lastRow"
        )
    }

    // --------------------------------------------------------------- helpers

    private fun worksheet(
        cols: String,
        sheetData: String,
        frozenHeader: Boolean,
        autoFilterRef: String?
    ): String {
        val view = if (frozenHeader) {
            "<sheetViews><sheetView workbookViewId=\"0\">" +
                "<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>" +
                "</sheetView></sheetViews>"
        } else {
            "<sheetViews><sheetView workbookViewId=\"0\"/></sheetViews>"
        }
        val filter = autoFilterRef?.let { "<autoFilter ref=\"$it\"/>" }.orEmpty()
        return XML_HEADER +
            "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
            view + cols + "<sheetData>" + sheetData + "</sheetData>" + filter + "</worksheet>"
    }

    private fun str(ref: String, text: String, style: Int = S_DEFAULT): String =
        "<c r=\"$ref\" s=\"$style\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(text)}</t></is></c>"

    private fun num(ref: String, value: Long, style: Int = S_DEFAULT): String =
        "<c r=\"$ref\" s=\"$style\"><v>$value</v></c>"

    private fun esc(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            when {
                ch == '&' -> sb.append("&amp;")
                ch == '<' -> sb.append("&lt;")
                ch == '>' -> sb.append("&gt;")
                ch == '"' -> sb.append("&quot;")
                // karakter kontrol XML 1.0 yang tidak valid dibuang
                ch.code < 0x20 && ch != '\n' && ch != '\r' && ch != '\t' -> Unit
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun ZipOutputStream.put(path: String, content: String) {
        putNextEntry(ZipEntry(path))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    // ------------------------------------------------------- static XML parts

    private const val XML_HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"

    private const val CONTENT_TYPES = XML_HEADER +
        "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
        "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>" +
        "<Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
        "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
        "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
        "<Override PartName=\"/xl/worksheets/sheet2.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" +
        "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>" +
        "</Types>"

    private const val ROOT_RELS = XML_HEADER +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>" +
        "</Relationships>"

    private const val WORKBOOK = XML_HEADER +
        "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" " +
        "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">" +
        "<sheets>" +
        "<sheet name=\"Ringkasan\" sheetId=\"1\" r:id=\"rId1\"/>" +
        "<sheet name=\"Transaksi\" sheetId=\"2\" r:id=\"rId2\"/>" +
        "</sheets></workbook>"

    private const val WORKBOOK_RELS = XML_HEADER +
        "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
        "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>" +
        "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet2.xml\"/>" +
        "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>" +
        "</Relationships>"

    // 0 default | 1 header | 2 angka #,##0 | 3 tanggal | 4 tebal | 5 tebal + angka
    private const val STYLES = XML_HEADER +
        "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
        "<numFmts count=\"1\"><numFmt numFmtId=\"164\" formatCode=\"dd/mm/yyyy\"/></numFmts>" +
        "<fonts count=\"3\">" +
        "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
        "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>" +
        "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font>" +
        "</fonts>" +
        "<fills count=\"3\">" +
        "<fill><patternFill patternType=\"none\"/></fill>" +
        "<fill><patternFill patternType=\"gray125\"/></fill>" +
        "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF3F51B5\"/><bgColor indexed=\"64\"/></patternFill></fill>" +
        "</fills>" +
        "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>" +
        "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
        "<cellXfs count=\"6\">" +
        "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
        "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\"/></xf>" +
        "<xf numFmtId=\"3\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
        "<xf numFmtId=\"164\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
        "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>" +
        "<xf numFmtId=\"3\" fontId=\"2\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyNumberFormat=\"1\"/>" +
        "</cellXfs>" +
        "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>" +
        "</styleSheet>"
}