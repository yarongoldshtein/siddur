package com.yarongoldshtein.siddur

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SettingsScreen(store: SettingsStore, onBack: () -> Unit) {
    val s by store.settings.collectAsState()
    var choosePlace by remember { mutableStateOf(false) }

    Scaffold(topBar = { BackTopBar("הגדרות", onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionTitle("נוסח")
            RadioRows(Nusach.entries, s.nusach, { it.label }) { v -> store.update { it.copy(nusach = v) } }
            SectionTitle("טקסט")
            Text("גודל הטקסט", Modifier.padding(horizontal = 16.dp))
            Slider(
                value = s.textScale,
                onValueChange = { v -> store.update { it.copy(textScale = v) } },
                valueRange = 0.7f..2.2f,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Text(
                SAMPLE_TEXT,
                Modifier.padding(horizontal = 16.dp),
                fontSize = (20 * s.textScale).sp,
                fontFamily = if (s.font == TextFont.SERIF) FontFamily.Serif else FontFamily.SansSerif,
            )
            SectionTitle("גופן")
            RadioRows(TextFont.entries, s.font, { it.label }) { v -> store.update { it.copy(font = v) } }
            SectionTitle("ערכת צבעים")
            RadioRows(ThemeMode.entries, s.theme, { it.label }) { v -> store.update { it.copy(theme = v) } }
            SwitchRow(
                "צנזור השם",
                s.censorName,
                subtitle = "שמות הקודש כמו בסידורים רבים: ה׳, אל-הים, אדו-ני, שד-י",
            ) { v -> store.update { it.copy(censorName = v) } }
            SwitchRow("המסך נשאר דולק בזמן התפילה", s.keepScreenOn) { v -> store.update { it.copy(keepScreenOn = v) } }

            SectionTitle("תוספות לפי היום")
            SwitchRow(
                "להציג רק את מה שאומרים היום",
                s.autoInsertions,
                subtitle = if (s.autoInsertions) "למשל יעלה ויבוא מופיע רק בראש חודש" else "כל התוספות מוצגות, ומה שלא אומרים היום מעומעם",
            ) { v -> store.update { it.copy(autoInsertions = v) } }
            SwitchRow(
                "מתפלל ביחיד",
                s.alone,
                subtitle = "בלי קדיש, ברכו, חזרת הש\"ץ, קדושה, ברכת כהנים וקריאת התורה",
            ) { v -> store.update { it.copy(alone = v) } }
            SwitchRow("הלכות והערות", s.showNotes, subtitle = "הסברים והלכות מתוך הסידור, באותיות קטנות") { v -> store.update { it.copy(showNotes = v) } }
            Text("מיקום", Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp))
            Text(
                "משפיע על ותן טל ומטר, על הלל ועל ימי חג",
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RadioRows(listOf(true, false), s.inIsrael, { if (it) "ארץ ישראל" else "חוץ לארץ" }) { v -> store.update { it.copy(inIsrael = v) } }

            SectionTitle("זמני היום")
            Text(
                "מיקום: ${s.place.name}${if (s.place.approximate) " (מיקום מקורב)" else ""}",
                Modifier.fillMaxWidth().clickable { choosePlace = true }.padding(horizontal = 16.dp, vertical = 12.dp),
                color = MaterialTheme.colorScheme.primary,
            )
            Text("סוף זמן ק\"ש ותפילה במסך הראשי", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            RadioRows(ShmaOpinion.entries, s.shmaOpinion, { it.label }) { v -> store.update { it.copy(shmaOpinion = v) } }
            Text("עלות השחר וזמני המג\"א", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            RadioRows(DawnMethod.entries, s.dawn, { it.label }) { v -> store.update { it.copy(dawn = v) } }
            Text("צאת הכוכבים", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            RadioRows(NightMethod.entries, s.night, { it.label }) { v -> store.update { it.copy(night = v) } }

            Text(
                "יש לבדוק את הזמנים מול לוח מוסמך לפני שסומכים עליהם להלכה.",
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "האפליקציה חינמית וללא פרסומות.",
                Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val context = LocalContext.current
            OutlinedButton(
                onClick = { openFeedback(context) },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) { Text("משוב ודיווח על תקלות") }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (choosePlace) PlaceDialog(store, onDismiss = { choosePlace = false })
}

/** The text-size sample: words from the siddur without the Divine Name. */
const val SAMPLE_TEXT = "מוֹדֶה אֲנִי לְפָנֶיךָ"

/** The feedback form (Google Forms) in the browser. */
private fun openFeedback(context: Context) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FEEDBACK_URL)).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: ActivityNotFoundException) {
        // No browser: nothing to open.
    }
}

const val FEEDBACK_URL = "https://forms.gle/dDdne4rYxtTQwAxo7"
