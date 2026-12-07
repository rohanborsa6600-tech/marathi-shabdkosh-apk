package com.marathi.shabdkosh

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val SOURCES = listOf("दाते कर्वे / शासकीय", "तूळ पुळे", "इतर")

private val LETTER_ROWS = listOf(
    listOf("अ", "आ", "इ", "ई", "उ", "ऊ", "ए", "ऐ", "ओ", "औ", "क्ष"),
    listOf("क", "ख", "ग", "घ", "च", "छ", "ज", "झ", "ट", "ठ", "ड"),
    listOf("ढ", "ण", "त", "थ", "द", "ध", "न", "प", "फ", "ब", "भ"),
    listOf("म", "य", "र", "ल", "व", "श", "ष", "स", "ह", "ळ", "ज्ञ")
)

private val VOWELS = setOf("अ", "आ", "इ", "ई", "उ", "ऊ", "ए", "ऐ", "ओ", "औ")
private val MATRAS = listOf("", "ा", "ि", "ी", "ु", "ू", "ृ", "े", "ै", "ो", "ौ", "ं")

private fun buildBarakhadi(letter: String): List<String> {
    if (letter in VOWELS) return listOf(letter, "${letter}ं", "${letter}ः")
    val list = MATRAS.map { letter + it }.toMutableList()
    if (letter == "क") list.add("क्र")
    if (letter == "त") list.add("त्र")
    if (letter == "श") list.add("श्र")
    return list
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dbHelper = ShabdkoshDb(applicationContext)
        setContent {
            ShabdkoshApp(dbHelper)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShabdkoshApp(dbHelper: ShabdkoshDb) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("shabdkosh_prefs", Context.MODE_PRIVATE) }
    val clipboard = LocalClipboardManager.current

    var isDark by remember { mutableStateOf(prefs.getBoolean("dark", false)) }
    var fontSizeSp by remember { mutableFloatStateOf(prefs.getFloat("fs", 17f)) }
    var isReady by remember { mutableStateOf(false) }

    var query by remember { mutableStateOf("") }
    var searchMeanings by remember { mutableStateOf(false) }
    var showBookmarksOnly by remember { mutableStateOf(false) }

    var selectedLetter by remember { mutableStateOf<String?>(null) }
    var selectedPrefix by remember { mutableStateOf<String?>(null) }
    var letterShortcuts by remember { mutableStateOf<List<String>>(emptyList()) }

    var results by remember { mutableStateOf<List<WordEntry>>(emptyList()) }
    var activeEntry by remember { mutableStateOf<WordEntry?>(null) }
    var wotd by remember { mutableStateOf<WordEntry?>(null) }

    var bookmarks by remember {
        val raw = prefs.getStringSet("bm", emptySet()) ?: emptySet()
        mutableStateOf(raw.mapNotNull { it.toIntOrNull() }.toSet())
    }

    BackHandler(enabled = activeEntry != null || selectedLetter != null || showBookmarksOnly) {
        when {
            activeEntry != null -> activeEntry = null
            selectedLetter != null -> {
                selectedLetter = null
                selectedPrefix = null
            }
            showBookmarksOnly -> showBookmarksOnly = false
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            dbHelper.ensureReady()
            wotd = dbHelper.getRandomEntry()
        }
        isReady = true
    }

    LaunchedEffect(isReady, selectedLetter) {
        if (!isReady || selectedLetter == null) {
            letterShortcuts = emptyList()
            return@LaunchedEffect
        }
        letterShortcuts = withContext(Dispatchers.IO) {
            dbHelper.getTopShortcuts(selectedLetter!!)
        }
    }

    LaunchedEffect(isReady, query, searchMeanings, showBookmarksOnly, bookmarks, selectedLetter, selectedPrefix) {
        if (!isReady) return@LaunchedEffect
        results = withContext(Dispatchers.IO) {
            when {
                showBookmarksOnly -> dbHelper.getByIds(bookmarks.toList())
                query.isNotBlank() -> dbHelper.search(
                    query = query,
                    fuzzy = true,
                    searchInMeanings = searchMeanings,
                    sourceFilter = null,
                    alphaChar = null
                )
                selectedLetter != null -> dbHelper.search(
                    query = "",
                    fuzzy = false,
                    searchInMeanings = false,
                    sourceFilter = null,
                    alphaChar = selectedLetter,
                    prefixFilter = selectedPrefix
                )
                else -> emptyList()
            }
        }
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = Color(0xFFFB923C),
            background = Color(0xFF121212),
            surface = Color(0xFF1C1C1E),
            surfaceVariant = Color(0xFF2A2A2D)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF8B2E12),
            background = Color(0xFFFAF9F6),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF1ECE3)
        )
    }

    MaterialTheme(colorScheme = colorScheme) {
        Scaffold(
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        if (activeEntry != null || selectedLetter != null || showBookmarksOnly) {
                            IconButton(onClick = {
                                when {
                                    activeEntry != null -> activeEntry = null
                                    selectedLetter != null -> {
                                        selectedLetter = null
                                        selectedPrefix = null
                                    }
                                    else -> showBookmarksOnly = false
                                }
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "मागे")
                            }
                        }
                    },
                    title = {
                        Text(
                            text = when {
                                activeEntry != null -> activeEntry!!.word
                                selectedLetter != null -> "अक्षर: $selectedLetter"
                                showBookmarksOnly -> "आवडते शब्द"
                                else -> "मराठी शब्दकोश"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    actions = {
                        if (activeEntry == null) {
                            IconButton(onClick = {
                                showBookmarksOnly = !showBookmarksOnly
                                selectedLetter = null
                            }) {
                                Icon(
                                    if (showBookmarksOnly) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "आवडते",
                                    tint = if (showBookmarksOnly) MaterialTheme.colorScheme.primary else LocalContentColor.current
                                )
                            }
                        } else {
                            IconButton(onClick = {
                                fontSizeSp = (fontSizeSp - 1.5f).coerceAtLeast(13f)
                                prefs.edit().putFloat("fs", fontSizeSp).apply()
                            }) { Text("A-", fontWeight = FontWeight.Bold) }
                            IconButton(onClick = {
                                fontSizeSp = (fontSizeSp + 1.5f).coerceAtMost(24f)
                                prefs.edit().putFloat("fs", fontSizeSp).apply()
                            }) { Text("A+", fontWeight = FontWeight.Bold) }
                        }
                        IconButton(onClick = {
                            isDark = !isDark
                            prefs.edit().putBoolean("dark", isDark).apply()
                        }) {
                            Icon(if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode, contentDescription = "थीम")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
            }
        ) { padding ->
            if (!isReady) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("७२,५५७ शब्दांचा शब्दकोश तयार होत आहे…")
                    }
                }
            } else if (activeEntry != null) {
                val entry = activeEntry!!
                val isBm = bookmarks.contains(entry.id)
                val etymMatch = Regex("\\[([^\\]]{2,90})]").find(entry.description)?.groupValues?.getOrNull(1)
                val xrefs = Regex("([ऀ-ॿ]{2,20})\\s+पहा").findAll(entry.description).map { it.groupValues[1] }.distinct().toList()

                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.word, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(4.dp))
                            Text(SOURCES.getOrElse(entry.sourceId) { "इतर" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row {
                            IconButton(onClick = {
                                val next = if (isBm) bookmarks - entry.id else bookmarks + entry.id
                                bookmarks = next
                                prefs.edit().putStringSet("bm", next.map { it.toString() }.toSet()).apply()
                            }) {
                                Icon(if (isBm) Icons.Default.Star else Icons.Default.StarBorder, null, tint = if (isBm) MaterialTheme.colorScheme.primary else LocalContentColor.current)
                            }
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString("${entry.word}\n${entry.description}"))
                                Toast.makeText(context, "कॉपी केले!", Toast.LENGTH_SHORT).show()
                            }) { Icon(Icons.Default.ContentCopy, null) }
                            IconButton(onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_TEXT, "${entry.word}\n\n${entry.description}")
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "शेअर करा"))
                            }) { Icon(Icons.Default.Share, null) }
                        }
                    }

                    HorizontalDivider(Modifier.padding(vertical = 14.dp))
                    Text(entry.description.replace('\u00a0', ' '), fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp * 1.6f).sp)

                    if (etymMatch != null) {
                        Spacer(Modifier.height(16.dp))
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                            Text("व्युत्पत्ती: $etymMatch", modifier = Modifier.padding(12.dp, 8.dp), fontSize = 13.sp)
                        }
                    }

                    if (xrefs.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        Text("संबंधित शब्द:", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(xrefs) { xr ->
                                SuggestionChip(onClick = { activeEntry = null; selectedLetter = null; query = xr }, label = { Text("$xr →") })
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(padding)) {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = {
                                    query = it
                                    showBookmarksOnly = false
                                    if (it.isNotEmpty()) selectedLetter = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { Text("शब्द शोधा… (मराठी किंवा Roman)") },
                                leadingIcon = { Icon(Icons.Default.Search, null) },
                                trailingIcon = {
                                    if (query.isNotEmpty()) {
                                        IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, null) }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(28.dp)
                            )
                            if (query.isNotEmpty()) {
                                FilterChip(
                                    selected = searchMeanings,
                                    onClick = { searchMeanings = !searchMeanings },
                                    label = { Text("अर्थातूनही शोधा") },
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }

                    if (showBookmarksOnly || query.isNotBlank()) {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(results, key = { it.id }) { item ->
                                DictionaryRow(item) { activeEntry = item }
                            }
                        }
                    } else if (selectedLetter != null) {
                        val barakhadi = remember(selectedLetter) { buildBarakhadi(selectedLetter!!) }
                        Column(Modifier.fillMaxSize()) {
                            // Row 1: Barakhadi
                            Text(
                                "बाराखडी",
                                modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 4.dp),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                item {
                                    FilterChip(
                                        selected = selectedPrefix == null,
                                        onClick = { selectedPrefix = null },
                                        label = { Text("सर्व ($selectedLetter)") }
                                    )
                                }
                                items(barakhadi) { bk ->
                                    FilterChip(
                                        selected = selectedPrefix == bk,
                                        onClick = { selectedPrefix = if (selectedPrefix == bk) null else bk },
                                        label = { Text(bk, fontSize = 15.sp, fontWeight = FontWeight.Medium) }
                                    )
                                }
                            }

                            // Row 2: Smart Shortcuts for that letter
                            if (letterShortcuts.isNotEmpty()) {
                                Text(
                                    "झटपट शॉर्टकट्स",
                                    modifier = Modifier.padding(start = 14.dp, top = 6.dp, bottom = 4.dp),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(letterShortcuts) { sc ->
                                        SuggestionChip(
                                            onClick = { selectedPrefix = if (selectedPrefix == sc) null else sc },
                                            label = { Text("$sc…") }
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(Modifier.padding(top = 6.dp))
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(results, key = { it.id }) { item ->
                                    DictionaryRow(item) { activeEntry = item }
                                }
                            }
                        }
                    } else {
                        // Main Page: 4-Row Letter Grid + Word of the Day
                        Column(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp)
                        ) {
                            Text(
                                "अक्षर निवडा",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(bottom = 10.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                LETTER_ROWS.forEach { rowLetters ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        rowLetters.forEach { ch ->
                                            ElevatedCard(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .clickable {
                                                        selectedLetter = ch
                                                        selectedPrefix = null
                                                    },
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    Text(ch, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (wotd != null) {
                                Spacer(Modifier.height(22.dp))
                                Text(
                                    "आजचा शब्द",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                OutlinedCard(
                                    modifier = Modifier.fillMaxWidth().clickable { activeEntry = wotd },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text(wotd!!.word, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.height(4.dp))
                                        Text(wotd!!.description, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DictionaryRow(item: WordEntry, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(item.word, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(SOURCES.getOrElse(item.sourceId) { "" }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            item.description.replace('\u00a0', ' '),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    HorizontalDivider(thickness = 0.5.dp)
}
