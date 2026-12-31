package com.knotit.app.ui.profile

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.knotit.app.BuildConfig
import com.knotit.app.core.theme.KnotTheme
import com.knotit.app.data.local.ThemeMode
import com.knotit.app.data.local.WeekStartDay
import com.knotit.app.data.remote.AuthErrorMapper
import com.knotit.app.ui.components.KnotBottomSheet
import com.knotit.app.ui.components.SoftPaperCard
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val GITHUB_URL = "https://github.com/CookieLau/knotit"

private enum class EmailAuthMode {
    SIGN_IN,
    SIGN_UP
}

private enum class InfoSheet(val title: String, val body: String) {
    PRIVACY(
        "隐私政策",
        "本地优先：所有事项、结绳记录与照片默认只保存在你的手机上，不登录即可完整使用全部本地功能。\n\n" +
            "仅在你主动登录账号（Google 或邮箱）并开启云同步后，才会把事项、记录（以及可选的压缩照片）同步到你个人隔离的云端空间，仅你本人可访问。\n\n" +
            "你始终可以：导出完整备份（ZIP）、导出可读表格（CSV）、登出并选择是否保留本地数据，或一键“永久删除云端数据并注销”。\n\n" +
            "权限：通知权限仅用于每日温和提醒；相册/相机仅在你主动添加图片时使用。\n\n" +
            "完整条款见仓库 PRIVACY_POLICY.md。"
    ),
    LICENSE(
        "开源许可证（GPL-3.0）",
        "结绳记（Knot It）以 GNU GPL-3.0 许可证开源。\n\n" +
            "你可以自由使用、研究、修改并再分发本软件；再分发的衍生作品需同样以 GPL-3.0 开源，并保留原作者版权声明。\n\n" +
            "本软件不提供任何明示或暗示的担保。完整许可证文本见仓库 LICENSE 文件。\n\n$GITHUB_URL"
    ),
    DISCLAIMER(
        "非医疗建议与免责声明",
        "结绳记是个人时间与事项的记录工具，不是医疗器械，亦不提供任何医疗、诊断或治疗建议。\n\n" +
            "应用中的节律、提醒与“已空档 N 天”等文字仅为客观记录与温和提示，不构成健康或医学判断。\n\n" +
            "如有身体不适或健康疑问，请及时咨询专业医生。因使用本软件产生的任何决策与后果，由使用者自行承担。"
    )
}

private tailrec fun Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = viewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = KnotTheme.colors
    val type = KnotTheme.typography
    val prefs by viewModel.preferences.collectAsState()
    val message by viewModel.message.collectAsState()
    val busy by viewModel.busy.collectAsState()

    var editingNickname by remember { mutableStateOf(false) }
    var showEmailAuth by remember { mutableStateOf(false) }
    var showSignOut by remember { mutableStateOf(false) }
    var showDeleteCloud by remember { mutableStateOf(false) }
    var infoSheet by remember { mutableStateOf<InfoSheet?>(null) }

    LaunchedEffect(prefs.isSignedIn) {
        if (prefs.isSignedIn) {
            showEmailAuth = false
        }
    }

    val exportZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(viewModel::exportBackup)
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let(viewModel::exportCsv)
    }
    val importDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importBackup)
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setRemindersEnabled(true)
        else viewModel.reportSignInProblem("未授予通知权限，提醒暂不可用（可在系统设置中开启）")
    }

    fun signInWithGoogle() {
        if (busy) return
        val clientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (clientId.isBlank()) {
            // Dual-channel fallback: use Supabase OAuth Browser/PKCE flow
            viewModel.signInWithGoogleOAuth()
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            viewModel.reportSignInProblem("当前页面无法拉起 Google 登录，请稍后重试")
            return
        }
        scope.launch {
            try {
                val option = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .build()
                val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
                val result = CredentialManager.create(activity).getCredential(activity, request)
                val cred = result.credential
                if (cred is CustomCredential &&
                    cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val google = GoogleIdTokenCredential.createFrom(cred.data)
                    viewModel.signInWithIdToken(google.idToken, null, google.displayName)
                } else {
                    viewModel.reportSignInProblem("暂时无法识别登录凭据，本地功能不受影响")
                }
            } catch (_: GetCredentialCancellationException) {
                viewModel.reportSignInProblem("已取消 Google 登录")
            } catch (_: NoCredentialException) {
                viewModel.reportSignInProblem("未检测到可用的 Google 账号，请先在系统设置中登录 Google 账号后重试")
            } catch (_: GetCredentialException) {
                viewModel.reportSignInProblem("暂时无法拉起 Google 登录，请检查网络与 Google Play 服务，本地功能不受影响")
            } catch (_: Exception) {
                viewModel.reportSignInProblem("登录未完成或网络不可用，本地功能不受影响")
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().background(colors.bgPrimary)) {
        // Top bar: background flush to top; title respects status bar / cutout.
        Box(Modifier.fillMaxWidth().background(colors.bgHeroTop)) {
            Text(
                "我的",
                style = type.screenTitle,
                color = colors.textPrimary,
                modifier = Modifier
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            )
        }

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            message?.let {
                Text(
                    it, style = type.bodySmall, color = colors.textSecondary,
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceCard)
                        .border(1.dp, colors.cardHairline, RoundedCornerShape(12.dp))
                        .clickable { viewModel.consumeMessage() }
                        .padding(12.dp),
                )
            }

            // ---- Profile & Cloud Sync ----
            SoftPaperCard(Modifier.fillMaxWidth()) {
                Text("个人与云同步", style = type.cardTitle, color = colors.textPrimary)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { editingNickname = true }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("昵称", style = type.body, color = colors.textSecondary, modifier = Modifier.weight(1f))
                    Text(prefs.displayName, style = type.body, color = colors.textPrimary)
                    Text("  ✎", style = type.body, color = colors.textMuted)
                }
                HairlineDivider()
                if (prefs.isSignedIn) {
                    InfoRow("已绑定账号", prefs.signedInEmail ?: "已登录账号")
                    InfoRow("上次同步", formatSyncTime(prefs.lastSyncTimestamp))
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("立即同步", enabled = !busy, primary = true) { viewModel.syncNow() }
                        PillButton("登出", enabled = !busy) { showSignOut = true }
                    }
                } else {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton(
                            text = if (busy) "正在连接…" else "使用 Google 账号登录",
                            enabled = !busy,
                            primary = true,
                            modifier = Modifier.fillMaxWidth(),
                        ) { signInWithGoogle() }
                        PillButton(
                            text = "邮箱账号登录 / 注册",
                            enabled = !busy,
                            primary = false,
                            modifier = Modifier.fillMaxWidth(),
                        ) { showEmailAuth = true }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "不登录亦可完整使用全部本地功能",
                    style = type.caption, color = colors.textMuted,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    syncStatusLine(prefs.isSignedIn, prefs.lastSyncMessage),
                    style = type.caption, color = colors.textSecondary,
                )
                HairlineDivider()
                SwitchRow("同步图文记录中的压缩照片", prefs.photoCloudSyncEnabled) { viewModel.setPhotoSync(it) }
                if (prefs.isSignedIn) {
                    HairlineDivider()
                    Text(
                        "永久删除云端数据并注销",
                        style = type.body, color = colors.sealRed,
                        modifier = Modifier.fillMaxWidth().clickable { showDeleteCloud = true }.padding(vertical = 10.dp),
                    )
                }
            }

            // ---- Preferences ----
            SoftPaperCard(Modifier.fillMaxWidth()) {
                Text("偏好设置", style = type.cardTitle, color = colors.textPrimary)
                Spacer(Modifier.height(10.dp))
                Text("每周起始日", style = type.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(6.dp))
                ChoiceRow(
                    options = listOf("周一开始" to WeekStartDay.MONDAY, "周日开始" to WeekStartDay.SUNDAY),
                    selected = prefs.weekStartDay,
                    onSelect = viewModel::setWeekStart,
                )
                Spacer(Modifier.height(12.dp))
                Text("外观主题", style = type.bodySmall, color = colors.textSecondary)
                Spacer(Modifier.height(6.dp))
                ChoiceRow(
                    options = listOf("跟随系统" to ThemeMode.SYSTEM, "宣纸晨光" to ThemeMode.LIGHT, "烛光夜读" to ThemeMode.DARK),
                    selected = prefs.themeMode,
                    onSelect = viewModel::setTheme,
                )
                HairlineDivider()
                SwitchRow("每日温和提醒", prefs.remindersEnabled) { on ->
                    if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else viewModel.setRemindersEnabled(on)
                }
                if (prefs.remindersEnabled) {
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            TimePickerDialog(
                                context,
                                { _, h, m -> viewModel.setReminderTime(h, m) },
                                prefs.dailyReminderHour, prefs.dailyReminderMinute, true,
                            ).show()
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("提醒时间", style = type.body, color = colors.textSecondary, modifier = Modifier.weight(1f))
                        Text(
                            "%02d:%02d".format(prefs.dailyReminderHour, prefs.dailyReminderMinute),
                            style = type.body, color = colors.textPrimary,
                        )
                    }
                }
                HairlineDivider()
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("语言", style = type.body, color = colors.textSecondary, modifier = Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text("简体中文", style = type.body, color = colors.textPrimary)
                        Text("更多语言即将支持", style = type.caption, color = colors.textMuted)
                    }
                }
            }

            // ---- Data sovereignty ----
            SoftPaperCard(Modifier.fillMaxWidth()) {
                Text("数据主权", style = type.cardTitle, color = colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                ActionRow("导出完整备份（ZIP）") { exportZip.launch("knotit_backup_${stamp()}.zip") }
                HairlineDivider()
                ActionRow("导入备份（ZIP / JSON）") {
                    importDoc.launch(arrayOf("application/zip", "application/json", "application/octet-stream", "text/plain"))
                }
                HairlineDivider()
                ActionRow("导出可读表格（CSV）") { exportCsv.launch("knotit_${stamp()}.csv") }
            }

            // ---- About ----
            SoftPaperCard(Modifier.fillMaxWidth()) {
                Text("关于与合规", style = type.cardTitle, color = colors.textPrimary)
                Spacer(Modifier.height(4.dp))
                InfoRow("版本", BuildConfig.VERSION_NAME)
                HairlineDivider()
                ActionRow("GitHub 开源仓库") {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                HairlineDivider()
                ActionRow("隐私政策") { infoSheet = InfoSheet.PRIVACY }
                HairlineDivider()
                ActionRow("开源许可证（GPL-3.0）") { infoSheet = InfoSheet.LICENSE }
                HairlineDivider()
                ActionRow("非医疗建议与免责声明") { infoSheet = InfoSheet.DISCLAIMER }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showEmailAuth) {
        EmailAuthSheet(
            busy = busy,
            serverMessage = message,
            onClearMessage = viewModel::consumeMessage,
            onDismiss = { showEmailAuth = false },
            onSignIn = { email, password -> viewModel.signInWithEmail(email, password) },
            onSignUp = { email, password -> viewModel.signUpWithEmail(email, password) },
        )
    }

    if (editingNickname) {
        var draft by remember(prefs.displayName) { mutableStateOf(prefs.displayName) }
        KnotBottomSheet(onDismissRequest = { editingNickname = false }) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("修改昵称", style = type.cardTitle, color = colors.textPrimary)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = draft, onValueChange = { if (it.length <= 20) draft = it },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                PillButton("保存", primary = true, modifier = Modifier.fillMaxWidth()) {
                    viewModel.setNickname(draft)
                    editingNickname = false
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    infoSheet?.let { sheet ->
        KnotBottomSheet(onDismissRequest = { infoSheet = null }) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(sheet.title, style = type.cardTitle, color = colors.textPrimary)
                Spacer(Modifier.height(12.dp))
                Text(sheet.body, style = type.body, color = colors.textSecondary)
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showSignOut) {
        AlertDialog(
            onDismissRequest = { showSignOut = false },
            containerColor = colors.surfaceSheet,
            title = { Text("登出账号", color = colors.textPrimary) },
            text = { Text("是否保留本机上的记录？选择“保留”不会丢失任何本地数据。", color = colors.textSecondary) },
            confirmButton = {
                TextButton(onClick = { showSignOut = false; viewModel.signOut(false) }) { Text("保留本地数据", color = colors.textPrimary) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showSignOut = false }) { Text("取消", color = colors.textMuted) }
                    TextButton(onClick = { showSignOut = false; viewModel.signOut(true) }) { Text("清除本地数据", color = colors.sealRed) }
                }
            },
        )
    }
    if (showDeleteCloud) {
        AlertDialog(
            onDismissRequest = { showDeleteCloud = false },
            containerColor = colors.surfaceSheet,
            title = { Text("永久删除云端数据并注销？", color = colors.textPrimary) },
            text = {
                Text(
                    "将清空云端属于你的全部事项、记录与照片，且无法恢复。本机数据不受影响。",
                    color = colors.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = { showDeleteCloud = false; viewModel.deleteCloudAccount() }) {
                    Text("确认永久删除", color = colors.sealRed)
                }
            },
            dismissButton = { TextButton(onClick = { showDeleteCloud = false }) { Text("取消", color = colors.textMuted) } },
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun EmailAuthSheet(
    busy: Boolean,
    serverMessage: String?,
    onClearMessage: () -> Unit,
    onDismiss: () -> Unit,
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (email: String, password: String) -> Unit,
) {
    val colors = KnotTheme.colors
    val type = KnotTheme.typography
    var mode by remember { mutableStateOf(EmailAuthMode.SIGN_IN) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = colors.sealRed,
        unfocusedBorderColor = colors.cardHairline,
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedLabelColor = colors.sealRed,
        unfocusedLabelColor = colors.textMuted,
        cursorColor = colors.sealRed,
        focusedContainerColor = colors.bgPrimary,
        unfocusedContainerColor = colors.bgPrimary,
    )

    KnotBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("邮箱账号云同步", style = type.cardTitle, color = colors.textPrimary)
            Text(
                "使用邮箱登录或注册，即可在多设备间自动同步结绳记录与压缩照片。",
                style = type.bodySmall,
                color = colors.textSecondary,
            )

            ChoiceRow(
                options = listOf("邮箱登录" to EmailAuthMode.SIGN_IN, "注册新账号" to EmailAuthMode.SIGN_UP),
                selected = mode,
                onSelect = {
                    mode = it
                    validationError = null
                    onClearMessage()
                },
            )

            OutlinedTextField(
                value = email,
                onValueChange = {
                    email = it
                    validationError = null
                    onClearMessage()
                },
                label = { Text("邮箱地址") },
                placeholder = { Text("name@example.com", color = colors.textMuted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                ),
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    validationError = null
                    onClearMessage()
                },
                label = { Text("密码") },
                placeholder = { Text("至少 6 位字符", color = colors.textMuted) },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                trailingIcon = {
                    Text(
                        text = if (showPassword) "隐藏" else "显示",
                        style = type.caption,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .clickable { showPassword = !showPassword }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                },
                colors = fieldColors,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            val feedback = validationError ?: serverMessage
            feedback?.let { msg ->
                val isPositive = msg.startsWith("注册成功") || msg.contains("登录成功")
                Text(
                    text = msg,
                    style = type.caption,
                    color = if (isPositive) colors.textPrimary else colors.sealRed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isPositive) colors.bgPrimary else colors.sealRed.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            if (mode == EmailAuthMode.SIGN_UP) {
                Text(
                    "若服务端开启了邮箱验证，注册后请前往收件箱点击验证链接。",
                    style = type.caption,
                    color = colors.textMuted,
                )
            }

            PillButton(
                text = when {
                    busy -> "正在处理…"
                    mode == EmailAuthMode.SIGN_IN -> "登录并开启云同步"
                    else -> "注册并开启云同步"
                },
                enabled = !busy && email.isNotBlank() && password.isNotBlank(),
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                val err = AuthErrorMapper.validateEmailAndPassword(email, password)
                if (err != null) {
                    validationError = err
                    return@PillButton
                }
                if (mode == EmailAuthMode.SIGN_IN) {
                    onSignIn(email.trim(), password)
                } else {
                    onSignUp(email.trim(), password)
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

private fun stamp(): String = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(Date())

private fun formatSyncTime(ts: Long): String =
    if (ts <= 0L) "尚未同步" else SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(ts))

private fun syncStatusLine(signedIn: Boolean, lastMessage: String?): String = when {
    !signedIn -> "云端暂未连接，所有记录已安全保存在本机"
    lastMessage.isNullOrBlank() -> "云端已连接，记录会在联网时自动同步"
    else -> lastMessage
}

@Composable
private fun HairlineDivider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(KnotTheme.colors.cardHairline))
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = KnotTheme.typography.body, color = KnotTheme.colors.textSecondary, modifier = Modifier.weight(1f))
        Text(value, style = KnotTheme.typography.body, color = KnotTheme.colors.textPrimary, textAlign = TextAlign.End)
    }
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = KnotTheme.typography.body, color = KnotTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        Text("›", style = KnotTheme.typography.body, color = KnotTheme.colors.textMuted)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = KnotTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = KnotTheme.typography.body, color = c.textPrimary, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = c.sealRed, checkedThumbColor = c.surfaceCard,
                uncheckedTrackColor = c.cardHairline, uncheckedThumbColor = c.textMuted,
                uncheckedBorderColor = c.cardHairline,
            ),
        )
    }
}

@Composable
private fun PillButton(
    text: String,
    enabled: Boolean = true,
    primary: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = KnotTheme.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.5f)
            .clip(shape)
            .then(
                if (primary) Modifier.background(c.sealRed)
                else Modifier
                    .background(c.bgPrimary)
                    .border(1.dp, c.cardHairline, shape)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = KnotTheme.typography.label,
            color = if (primary) androidx.compose.ui.graphics.Color(0xFFFBF6EA) else c.textPrimary,
        )
    }
}

@Composable
private fun <T> ChoiceRow(options: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    val c = KnotTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (label, value) ->
            val on = value == selected
            val shape = RoundedCornerShape(50)
            Box(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(if (on) c.sealRed.copy(alpha = 0.14f) else c.bgPrimary)
                    .border(1.dp, if (on) c.sealRed else c.cardHairline, shape)
                    .clickable { onSelect(value) }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    maxLines = 1,
                    style = KnotTheme.typography.label,
                    color = if (on) c.sealRed else c.textSecondary,
                )
            }
        }
    }
}
