import io, re

root = 'android/app/src/main/java/com/buffer/timemanager/'

# =========================== SettingsScreen ===========================
p = root + 'ui/screens/SettingsScreen.kt'
s = io.open(p, encoding='utf-8').read()

# 1. 删「关于 / 升级」整块
start = s.find('        Spacer(Modifier.height(12.dp))\n\n        // ---------------- 关于 / 升级')
end = s.find('        Spacer(Modifier.height(96.dp))')
assert start > 0 and end > start, 'about block'
s = s[:start] + s[end:]

# 2. 删 UpgradeNote
i = s.find('@Composable\nprivate fun UpgradeNote(')
assert i > 0, 'UpgradeNote'
s = s[:i].rstrip() + '\n'

# 3. 签名加 anchor
s = s.replace('''fun SettingsScreen(
    container: AppContainer,
    settings: AppSettings,
) {''', '''fun SettingsScreen(
    container: AppContainer,
    settings: AppSettings,
    anchor: TapAnchor? = null,
) {''')

# 4. import
s = s.replace('import com.buffer.timemanager.ui.components.PillButton\n',
              'import com.buffer.timemanager.ui.components.PillButton\nimport com.buffer.timemanager.ui.components.TapAnchor\n')
s = s.replace('import com.buffer.timemanager.ui.components.SectionHeader\n',
              'import com.buffer.timemanager.ui.components.SectionHeader\nimport com.buffer.timemanager.ui.components.captureTapAnchor\n')

# 5. 三个数据行动作加锚点
s = s.replace('''                onClick = { exportLauncher.launch(arrayOf("application/json")) },''',
              '''                onClick = { exportLauncher.launch(arrayOf("application/json")) },
                modifier = Modifier.captureTapAnchor(anchor),''')
s = s.replace('''                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },''',
              '''                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                modifier = Modifier.captureTapAnchor(anchor),''')
s = s.replace('''                onClick = { confirmClear = true },''',
              '''                onClick = { confirmClear = true },
                modifier = Modifier.captureTapAnchor(anchor),''')

# 6. SettingActionRow 增加 modifier 参数
s = s.replace('''private fun SettingActionRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),''', '''private fun SettingActionRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),''')
io.open(p, 'w', encoding='utf-8').write(s)
print('settings ok')

# =========================== RecordsScreen ===========================
p = root + 'ui/screens/RecordsScreen.kt'
s = io.open(p, encoding='utf-8').read()

s = s.replace('''    onDeleteLog: (ActivityLog) -> Unit,
) {
    var filter by remember { mutableIntStateOf(0) }''', '''    onDeleteLog: (ActivityLog) -> Unit,
    anchor: TapAnchor? = null,
) {
    var filter by remember { mutableIntStateOf(0) }
    val entrancePlaying = rememberEntrancePlayback()''')

s = s.replace('import androidx.compose.foundation.lazy.LazyColumn\n',
              'import androidx.compose.foundation.lazy.LazyColumn\nimport androidx.compose.foundation.lazy.itemsIndexed\n')
s = s.replace('import com.buffer.timemanager.data.Tag\n',
              'import com.buffer.timemanager.data.Tag\nimport com.buffer.timemanager.ui.components.TapAnchor\nimport com.buffer.timemanager.ui.components.captureTapAnchor\nimport com.buffer.timemanager.ui.components.rememberEntrancePlayback\nimport com.buffer.timemanager.ui.components.staggerEnter\n')

s = s.replace('''                items(sortedExacts, key = { "exact-${it.id}" }) { event ->
                    RecordExactRow(event = event, tags = tags, onClick = { onExactClick(event) })
                }''', '''                itemsIndexed(sortedExacts, key = { _, it -> "exact-${it.id}" }) { index, event ->
                    RecordExactRow(
                        event = event,
                        tags = tags,
                        modifier = Modifier.staggerEnter(index, entrancePlaying).captureTapAnchor(anchor),
                        onClick = { onExactClick(event) },
                    )
                }''')
s = s.replace('''                items(sortedFuzzies, key = { "fuzzy-${it.id}" }) { event ->
                    RecordFuzzyRow(event = event, tags = tags, onClick = { onFuzzyClick(event) })
                }''', '''                itemsIndexed(sortedFuzzies, key = { _, it -> "fuzzy-${it.id}" }) { index, event ->
                    RecordFuzzyRow(
                        event = event,
                        tags = tags,
                        modifier = Modifier.staggerEnter(index, entrancePlaying).captureTapAnchor(anchor),
                        onClick = { onFuzzyClick(event) },
                    )
                }''')
s = s.replace('''                items(sortedLogs, key = { "log-${it.id}" }) { log ->
                    RecordLogRow(
                        log = log,
                        tags = tags,
                        onClick = { onLogClick(log) },''', '''                itemsIndexed(sortedLogs, key = { _, it -> "log-${it.id}" }) { index, log ->
                    RecordLogRow(
                        log = log,
                        tags = tags,
                        modifier = Modifier.staggerEnter(index, entrancePlaying).captureTapAnchor(anchor),
                        onClick = { onLogClick(log) },''')

s = s.replace('''private fun RecordRowShell(
    onClick: () -> Unit,
    accent: androidx.compose.ui.graphics.Color,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),''', '''private fun RecordRowShell(
    onClick: () -> Unit,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),''')

s = s.replace('''private fun RecordExactRow(event: ExactEvent, tags: List<Tag>, onClick: () -> Unit) {
    RecordRowShell(onClick = onClick, accent = MaterialTheme.colorScheme.secondary) {''',
              '''private fun RecordExactRow(
    event: ExactEvent,
    tags: List<Tag>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    RecordRowShell(
        onClick = onClick,
        accent = MaterialTheme.colorScheme.secondary,
        modifier = modifier,
    ) {''')
s = s.replace('''private fun RecordFuzzyRow(event: FuzzyEvent, tags: List<Tag>, onClick: () -> Unit) {
    val done = event.status != FuzzyStatus.ACTIVE
    val urgency = urgencyOf(event)
    RecordRowShell(
        onClick = onClick,
        accent = if (done) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
    ) {''', '''private fun RecordFuzzyRow(
    event: FuzzyEvent,
    tags: List<Tag>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val done = event.status != FuzzyStatus.ACTIVE
    val urgency = urgencyOf(event)
    RecordRowShell(
        onClick = onClick,
        accent = if (done) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
        modifier = modifier,
    ) {''')

# 精确行时间：加 maxLines/不换行
s = s.replace('''                    text = "${event.startAt.hhmm()} – ${event.endAt.hhmm()}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.secondary,''', '''                    text = "${event.startAt.hhmm()} – ${event.endAt.hhmm()}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    softWrap = false,''')
io.open(p, 'w', encoding='utf-8').write(s)
print('records partially ok')
