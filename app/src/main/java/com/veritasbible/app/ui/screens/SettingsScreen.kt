package com.veritasbible.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veritasbible.app.BuildConfig
import com.veritasbible.app.data.BackupFile
import com.veritasbible.app.repository.BibleRepository
import com.veritasbible.app.ui.BibleViewModel
import com.veritasbible.app.ui.chapel.*
import com.veritasbible.app.ui.tr
import com.veritasbible.app.ui.trf

/** 설정: 화면, 백업, 지우기, 앱 정보. */
@Composable
fun SettingsScreen(viewModel: BibleViewModel, modifier: Modifier = Modifier) {
    val chapel = LocalChapel.current
    val accent = MaterialTheme.colorScheme.primary
    val theme by viewModel.themeMode.collectAsState()
    val language by viewModel.appLanguage.collectAsState()
    val installed by viewModel.isBibleDownloaded.collectAsState()
    val loading by viewModel.isDownloading.collectAsState()
    val progress by viewModel.downloadProgress.collectAsState()
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    // 파일을 고르고 돌아올 때 창이 닫혀 있어도 결과를 받도록 화면에 둔다.
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupFile.MIME)) { uri ->
        // 쓰지 못하면 창을 열어 두어 다른 자리에 다시 저장할 수 있게 한다.
        if (uri != null) viewModel.saveBackupFile(uri) { dialog = null }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
            Spacer(Modifier.height(18.dp))
            RoomTitle(tr("settings_title"))

            Part(tr("settings_theme_section"), tr("settings_theme_note"))
            Choice(listOf("SYSTEM" to tr("theme_system"), "LIGHT" to tr("theme_light"), "DARK" to tr("theme_dark")), theme, accent, "theme") { viewModel.setThemeMode(it) }

            Part(tr("language_section"), null)
            Choice(listOf("SYSTEM" to tr("lang_system"), "KO" to tr("lang_ko"), "EN" to tr("lang_en")), language, accent, "lang") { viewModel.setAppLanguage(it) }

            Part(tr("settings_backup_section"), tr("settings_backup_desc"))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ChapelButton(tr("settings_export_btn"), accent, true, Modifier.weight(1f).testTag("export_backup_trigger")) { dialog = SettingsDialog.EXPORT }
                ChapelButton(tr("settings_import_btn"), accent, false, Modifier.weight(1f).testTag("import_backup_trigger")) { dialog = SettingsDialog.IMPORT }
            }

            if (!installed || loading) {
                Part(tr("settings_data_section"), tr("settings_data_desc_not_loaded"))
                if (loading) PaneProgress(progress, trf("first_loading", (progress * 100).toInt()))
                else ChapelButton(tr("settings_data_download_btn"), accent, true, Modifier.fillMaxWidth().testTag("download_bible_settings_button")) { viewModel.downloadBibleData() }
            }

            Part(tr("settings_privacy_title"), tr("settings_privacy_desc"))

            Part(tr("settings_wipe_title"), tr("settings_wipe_desc"))
            ChapelButton(tr("settings_wipe_btn"), accent, false, Modifier.testTag("wipe_data_trigger")) { dialog = SettingsDialog.WIPE }

            Spacer(Modifier.height(44.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Veritas Bible", style = WholeWords.copy(fontFamily = Scripture, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = chapel.ink))
                    Text(BuildConfig.VERSION_NAME, style = WholeWords.copy(fontFamily = Ui, fontSize = 13.sp, color = chapel.soft))
                }
                TextButton(onClick = { dialog = SettingsDialog.LICENSES }, modifier = Modifier.testTag("licenses_button")) { Text(tr("settings_licenses")) }
            }
            Spacer(Modifier.height(36.dp))
        }
    }

    when (dialog) {
        SettingsDialog.EXPORT -> ExportDialog(viewModel, onSave = { save.launch("veritas-bible-${BibleRepository.todayString()}.txt") }) {
            viewModel.dropMadeBackup()
            dialog = null
        }
        SettingsDialog.IMPORT -> ImportDialog(viewModel) { dialog = null }
        SettingsDialog.LICENSES -> LicensesDialog { dialog = null }
        SettingsDialog.WIPE -> AlertDialog(
            onDismissRequest = { dialog = null }, containerColor = chapel.raised,
            title = { Text(tr("wipe_confirm_title"), style = MaterialTheme.typography.titleLarge) },
            text = { Text(tr("wipe_confirm_desc"), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = { viewModel.wipeAllUserData(); dialog = null }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error), modifier = Modifier.testTag("confirm_wipe_button")) { Text(tr("wipe_confirm_btn")) }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(tr("common_cancel")) } }
        )
        null -> Unit
    }
}

private enum class SettingsDialog { EXPORT, IMPORT, WIPE, LICENSES }

@Composable
private fun Part(title: String, note: String?) {
    Spacer(Modifier.height(38.dp))
    SectionLabel(title, Modifier.padding(bottom = 0.dp))
    if (note != null) Text(note, Modifier.padding(bottom = 14.dp), style = WholeWords.copy(fontFamily = Ui, fontSize = 14.sp, lineHeight = 23.sp, color = LocalChapel.current.soft))
}

@Composable
private fun ExportDialog(viewModel: BibleViewModel, onSave: () -> Unit, onDismiss: () -> Unit) {
    val chapel = LocalChapel.current
    val context = LocalContext.current
    var password by remember { mutableStateOf("") }
    val payload by viewModel.madeBackup.collectAsState()
    val message by viewModel.operationsMessage.collectAsState()
    var working by remember { mutableStateOf(false) }
    val copied = tr("backup_msg_copied")
    val tooLarge = tr("backup_msg_too_large")
    val chooser = tr("backup_share_btn")
    val noPicker = tr("backup_no_picker")
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.aboveKeyboard(), properties = TypingDialog, containerColor = chapel.raised,
        title = { Text(tr("backup_export_title"), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr(if (payload.isEmpty()) "backup_export_desc" else "backup_export_ready"), style = MaterialTheme.typography.bodyMedium)
                if (payload.isEmpty()) PasswordField(password, { password = it }, tr("backup_password_label"), "backup_password_field")
                else {
                    ChapelButton(tr("backup_save_file"), MaterialTheme.colorScheme.primary, true, Modifier.fillMaxWidth().testTag("save_backup_button")) {
                        try {
                            onSave()
                        } catch (_: ActivityNotFoundException) {
                            viewModel.setOperationsMessage(noPicker)
                        }
                    }
                    ChapelButton(tr("reader_copy_btn"), MaterialTheme.colorScheme.primary, false, Modifier.fillMaxWidth().testTag("copy_backup_button")) {
                        // 클립보드와 공유는 한 번에 넘길 수 있는 크기가 정해져 있어, 넘치면 앱이 꺼진다.
                        if (payload.length > MAX_INLINE) viewModel.setOperationsMessage(tooLarge)
                        else {
                            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Veritas Bible", payload))
                            viewModel.setOperationsMessage(copied)
                            onDismiss()
                        }
                    }
                    ChapelButton(tr("backup_share_btn"), MaterialTheme.colorScheme.primary, false, Modifier.fillMaxWidth().testTag("share_backup_button")) {
                        if (payload.length > MAX_INLINE) viewModel.setOperationsMessage(tooLarge)
                        else {
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, payload) }, chooser))
                            onDismiss()
                        }
                    }
                }
                // 화면 아래의 알림은 이 창에 가린다.
                message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("backup_message"), style = MaterialTheme.typography.bodyMedium, color = chapel.ink) }
            }
        },
        confirmButton = {
            if (payload.isEmpty()) TextButton(
                onClick = {
                    working = true
                    viewModel.exportBackup(password.trim()) { working = false }
                },
                enabled = password.isNotBlank() && !working, modifier = Modifier.testTag("generate_backup_button")
            ) { Text(tr(if (working) "backup_working" else "backup_create_btn")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("common_close")) } }
    )
}

/** 가려 적는 비밀번호. 되찾을 길이 없는 비밀번호라 적은 것을 눈으로 확인할 수 있게 한다. */
@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String, tag: String) {
    var shown by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true,
        visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
        // 보일 때는 보통 자판을 띄운다. 비밀번호 자판에서는 한글이 막히는 기기가 있다. 자동 고침이 비밀번호를 바꾸지 않게 한다.
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = if (shown) KeyboardType.Text else KeyboardType.Password),
        trailingIcon = {
            IconButton({ shown = !shown }, Modifier.testTag("${tag}_eye")) {
                Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, tr(if (shown) "password_hide" else "password_show"))
            }
        },
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

/** 클립보드·공유로 넘길 백업의 최대 길이. 바인더 한도(1MB, 글자당 2바이트)보다 넉넉히 작게 둔다. */
private const val MAX_INLINE = 200_000

@Composable
private fun ImportDialog(viewModel: BibleViewModel, onDismiss: () -> Unit) {
    val chapel = LocalChapel.current
    var pasted by remember { mutableStateOf("") }
    var fromFile by remember { mutableStateOf<String?>(null) }
    var password by remember { mutableStateOf("") }
    var wipeStudy by rememberSaveable { mutableStateOf(false) }
    val payload = fromFile ?: pasted.trim()
    val noPicker = tr("backup_no_picker")
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.readBackupFile(uri) { fromFile = it }
    }
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.aboveKeyboard(), properties = TypingDialog, containerColor = chapel.raised,
        title = { Text(tr("backup_import_title"), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(tr("backup_import_desc"), style = MaterialTheme.typography.bodyMedium)
                ChapelButton(tr(if (fromFile == null) "backup_open_file" else "backup_file_ready"), MaterialTheme.colorScheme.primary, fromFile == null, Modifier.fillMaxWidth().testTag("open_backup_button")) {
                    // 파일 앱마다 백업 파일의 종류를 다르게 알려 와서 종류를 가리지 않는다.
                    try {
                        file.launch(arrayOf("*/*"))
                    } catch (_: ActivityNotFoundException) {
                        viewModel.setOperationsMessage(noPicker)
                    }
                }
                if (fromFile == null) OutlinedTextField(
                    pasted, { pasted = it }, label = { Text(tr("backup_import_payload_label")) }, maxLines = 3,
                    textStyle = TextStyle(fontFamily = Ui, fontSize = 13.sp), modifier = Modifier.fillMaxWidth().testTag("import_payload_field")
                )
                PasswordField(password, { password = it }, tr("backup_import_password_label"), "import_password_field")
                Row(
                    Modifier.fillMaxWidth().toggleable(wipeStudy, role = Role.Switch) { wipeStudy = it }.testTag("import_wipe_study_switch"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(tr("backup_import_wipe_study"), style = MaterialTheme.typography.labelLarge, color = chapel.ink)
                        Text(tr(if (wipeStudy) "backup_import_wipe_study_on" else "backup_import_wipe_study_off"), style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = wipeStudy, onCheckedChange = null)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { viewModel.importBackup(payload, password.trim(), wipeStudy); onDismiss() },
                enabled = payload.isNotEmpty() && password.isNotBlank(), modifier = Modifier.testTag("confirm_import_button")
            ) { Text(tr("backup_import_btn")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("common_close")) } }
    )
}

@Composable
private fun LicensesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text = remember {
        listOf("NotoSerifKR-OFL.txt", "Pretendard-OFL.txt").joinToString("\n\n\n") { name -> context.assets.open("licenses/$name").bufferedReader().use { it.readText() } }
    }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = LocalChapel.current.raised,
        title = { Text(tr("settings_licenses"), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(tr("settings_licenses_desc"), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(14.dp))
                Text(text, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("common_close")) } }
    )
}
