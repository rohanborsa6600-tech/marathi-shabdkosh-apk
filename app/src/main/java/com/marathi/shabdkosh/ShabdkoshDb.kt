package com.marathi.shabdkosh

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream

data class WordEntry(
    val id: Int,
    val word: String,
    val sourceId: Int,
    val description: String
)

class ShabdkoshDb(private val context: Context) {
    private var db: SQLiteDatabase? = null

    fun ensureReady() {
        if (db != null) return
        val dbFile = context.getDatabasePath("shabdkosh.db")
        if (!dbFile.exists() || dbFile.length() < 1_000_000L) {
            dbFile.parentFile?.mkdirs()
            val tmpFile = File(dbFile.parentFile, "shabdkosh.db.tmp")
            context.assets.open("shabdkosh.db.gz").use { rawIn ->
                GZIPInputStream(rawIn, 65536).use { gzIn ->
                    FileOutputStream(tmpFile).use { out ->
                        gzIn.copyTo(out, 65536)
                    }
                }
            }
            if (dbFile.exists()) dbFile.delete()
            tmpFile.renameTo(dbFile)
        }
        db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
    }

    private fun toFuzzy(s: String): String {
        return s.replace(Regex("[\u200c\u200d\ufeff]"), "")
            .replace('ी', 'ि')
            .replace('ू', 'ु')
            .replace("ं", "")
            .replace("ँ", "")
            .replace('ष', 'स')
            .replace('श', 'स')
            .replace('ण', 'न')
            .lowercase()
    }

    fun getTopShortcuts(firstChar: String): List<String> {
        val database = db ?: return emptyList()
        val list = ArrayList<String>(10)
        database.rawQuery(
            "SELECT SUBSTR(word, 1, 2) AS p, COUNT(*) AS c FROM entries WHERE first_char = ? AND LENGTH(word) >= 2 GROUP BY p ORDER BY c DESC LIMIT 10",
            arrayOf(firstChar)
        ).use { c ->
            while (c.moveToNext()) {
                val p = c.getString(0)
                if (!p.isNullOrBlank()) list.add(p)
            }
        }
        return list
    }

    fun search(
        query: String,
        fuzzy: Boolean,
        searchInMeanings: Boolean,
        sourceFilter: Int?,
        alphaChar: String?,
        prefixFilter: String? = null
    ): List<WordEntry> {
        val database = db ?: return emptyList()
        val q = query.trim()
        val list = ArrayList<WordEntry>(150)

        if (searchInMeanings && q.isNotEmpty()) {
            val safeQ = q.replace("\"", "").trim()
            if (safeQ.isNotEmpty()) {
                val sql = buildString {
                    append("SELECT e.id, e.word, e.source_id, e.description FROM entries_fts f JOIN entries e ON e.id = f.rowid WHERE entries_fts MATCH ?")
                    if (sourceFilter != null) append(" AND e.source_id = $sourceFilter")
                    append(" LIMIT 120")
                }
                try {
                    database.rawQuery(sql, arrayOf("\"$safeQ\"*")).use { c ->
                        while (c.moveToNext()) {
                            list.add(WordEntry(c.getInt(0), c.getString(1), c.getInt(2), c.getString(3)))
                        }
                    }
                    if (list.isNotEmpty()) return list
                } catch (_: Exception) {
                }
            }
        }

        val whereParts = mutableListOf<String>()
        val args = mutableListOf<String>()

        if (sourceFilter != null) {
            whereParts.add("source_id = ?")
            args.add(sourceFilter.toString())
        }
        if (alphaChar != null) {
            whereParts.add("first_char = ?")
            args.add(alphaChar)
        }
        if (!prefixFilter.isNullOrEmpty()) {
            whereParts.add("word LIKE ?")
            args.add("$prefixFilter%")
        }

        if (q.isNotEmpty()) {
            val isRoman = q.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == ' ' }
            if (isRoman) {
                whereParts.add("word_roman LIKE ?")
                args.add("${q.lowercase()}%")
            } else if (fuzzy) {
                whereParts.add("word_fuzzy LIKE ?")
                args.add("${toFuzzy(q)}%")
            } else {
                whereParts.add("word LIKE ?")
                args.add("$q%")
            }
        }

        val whereClause = if (whereParts.isEmpty()) "" else "WHERE " + whereParts.joinToString(" AND ")
        val sql = "SELECT id, word, source_id, description FROM entries $whereClause LIMIT 150"

        database.rawQuery(sql, args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                list.add(WordEntry(c.getInt(0), c.getString(1), c.getInt(2), c.getString(3)))
            }
        }
        return list
    }

    fun getByIds(ids: List<Int>): List<WordEntry> {
        val database = db ?: return emptyList()
        if (ids.isEmpty()) return emptyList()
        val placeholders = ids.joinToString(",") { "?" }
        val args = ids.map { it.toString() }.toTypedArray()
        val list = ArrayList<WordEntry>(ids.size)
        database.rawQuery(
            "SELECT id, word, source_id, description FROM entries WHERE id IN ($placeholders)",
            args
        ).use { c ->
            while (c.moveToNext()) {
                list.add(WordEntry(c.getInt(0), c.getString(1), c.getInt(2), c.getString(3)))
            }
        }
        return list
    }

    fun getRandomEntry(): WordEntry? {
        val database = db ?: return null
        database.rawQuery(
            "SELECT id, word, source_id, description FROM entries WHERE id >= (ABS(RANDOM()) % 72000) + 1 LIMIT 1",
            null
        ).use { c ->
            if (c.moveToFirst()) {
                return WordEntry(c.getInt(0), c.getString(1), c.getInt(2), c.getString(3))
            }
        }
        return null
    }
}
