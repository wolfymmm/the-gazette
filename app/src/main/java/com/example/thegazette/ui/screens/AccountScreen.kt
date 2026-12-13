package com.example.thegazette.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.thegazette.R
import com.example.thegazette.data.model.AppLanguage
import com.example.thegazette.data.model.ThemeMode
import com.example.thegazette.data.settings.AppSettings
import com.example.thegazette.ui.components.GazetteDialog
import com.example.thegazette.ui.components.StatusText
import com.example.thegazette.ui.viewmodel.AccountViewModel
import com.example.thegazette.ui.viewmodel.AppViewModelProvider

private enum class AccountDialog { PROFILE, PRIVACY, NOTIFICATIONS, LANGUAGE, THEME }

@Composable
fun AccountScreen(
    viewModel: AccountViewModel = viewModel(factory = AppViewModelProvider.Factory)
) {
    val settings by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val cacheClearedText = stringResource(R.string.cache_cleared)
    val deniedText = stringResource(R.string.notifications_denied)

    // Дозвіл на сповіщення (Android 13+)
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.setNotifications(true)
        else Toast.makeText(context, deniedText, Toast.LENGTH_SHORT).show()
    }

    AccountContent(
        settings = settings,
        onSaveProfile = viewModel::updateProfile,
        onThemeSelected = viewModel::setTheme,
        onLanguageSelected = viewModel::setLanguage,
        onNotificationsChanged = { enabled ->
            val needsPermission = enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (needsPermission) {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.setNotifications(enabled)
            }
        },
        onClearCache = {
            viewModel.clearCache { Toast.makeText(context, cacheClearedText, Toast.LENGTH_SHORT).show() }
        }
    )
}

@Composable
fun AccountContent(
    settings: AppSettings,
    onSaveProfile: (String, String) -> Unit = { _, _ -> },
    onThemeSelected: (ThemeMode) -> Unit = {},
    onLanguageSelected: (AppLanguage) -> Unit = {},
    onNotificationsChanged: (Boolean) -> Unit = {},
    onClearCache: () -> Unit = {}
) {
    val scrollState = rememberScrollState()
    var openDialog by rememberSaveable { mutableStateOf<AccountDialog?>(null) }

    val themeLabel = stringResource(
        when (settings.theme) {
            ThemeMode.SYSTEM -> R.string.theme_system
            ThemeMode.LIGHT -> R.string.theme_light
            ThemeMode.DARK -> R.string.theme_dark
        }
    )
    val languageLabel = stringResource(
        if (settings.language == AppLanguage.UK) R.string.language_ukrainian else R.string.language_english
    )

    Scaffold(
        topBar = {
            // Заголовок точно на рівні TopAppBar інших екранів
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.profile),
                    fontSize = 24.sp,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Аватар користувача
            Image(
                painter = painterResource(id = R.drawable.img_avatar),
                contentDescription = stringResource(R.string.profile_picture),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(86.dp)
                    .clip(CircleShape)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Ім'я користувача
            Text(
                text = settings.profile.name,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Пошта
            Text(
                text = settings.profile.email,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
            )

            Spacer(modifier = Modifier.height(28.dp))

            // --- Секція Account ---
            SectionTitle(title = stringResource(R.string.section_account))

            Spacer(modifier = Modifier.height(8.dp))

            SettingsCard {
                AccountSettingsItem(
                    iconRes = R.drawable.ic_account,
                    title = stringResource(R.string.manage_profile),
                    onClick = { openDialog = AccountDialog.PROFILE }
                )
                AccountSettingsItem(
                    iconRes = R.drawable.ic_security,
                    title = stringResource(R.string.privacy_data),
                    onClick = { openDialog = AccountDialog.PRIVACY }
                )
                AccountSettingsItem(
                    iconRes = R.drawable.ic_notifications,
                    title = stringResource(R.string.notifications),
                    value = stringResource(if (settings.notificationsEnabled) R.string.state_on else R.string.state_off),
                    onClick = { openDialog = AccountDialog.NOTIFICATIONS }
                )
                AccountSettingsItem(
                    iconRes = R.drawable.ic_language,
                    title = stringResource(R.string.language),
                    value = languageLabel,
                    onClick = { openDialog = AccountDialog.LANGUAGE }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // --- Секція Preferences ---
            SectionTitle(title = stringResource(R.string.section_preferences))

            Spacer(modifier = Modifier.height(8.dp))

            SettingsCard {
                AccountSettingsItem(
                    iconRes = R.drawable.ic_theme,
                    title = stringResource(R.string.theme),
                    value = themeLabel,
                    onClick = { openDialog = AccountDialog.THEME }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    when (openDialog) {
        AccountDialog.PROFILE -> ProfileDialog(
            initialName = settings.profile.name,
            initialEmail = settings.profile.email,
            onSave = { name, email ->
                onSaveProfile(name, email)
                openDialog = null
            },
            onDismiss = { openDialog = null }
        )

        AccountDialog.PRIVACY -> GazetteDialog(
            title = stringResource(R.string.privacy_data),
            onDismiss = { openDialog = null }
        ) {
            Column {
                Text(stringResource(R.string.privacy_description), fontSize = 13.sp, lineHeight = 19.sp)
                Spacer(modifier = Modifier.height(12.dp))
                TextButton(onClick = {
                    onClearCache()
                    openDialog = null
                }) {
                    Text(stringResource(R.string.clear_cache), fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        AccountDialog.NOTIFICATIONS -> GazetteDialog(
            title = stringResource(R.string.notifications),
            onDismiss = { openDialog = null }
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        stringResource(R.string.notifications_switch),
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = settings.notificationsEnabled,
                        onCheckedChange = onNotificationsChanged,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = MaterialTheme.colorScheme.primary,
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                StatusText(stringResource(R.string.notifications_description))
            }
        }

        AccountDialog.LANGUAGE -> ChoiceDialog(
            title = stringResource(R.string.language),
            options = listOf(
                AppLanguage.EN to stringResource(R.string.language_english),
                AppLanguage.UK to stringResource(R.string.language_ukrainian)
            ),
            selected = settings.language,
            onSelect = {
                onLanguageSelected(it)
                openDialog = null
            },
            onDismiss = { openDialog = null }
        )

        AccountDialog.THEME -> ChoiceDialog(
            title = stringResource(R.string.theme),
            options = listOf(
                ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                ThemeMode.LIGHT to stringResource(R.string.theme_light),
                ThemeMode.DARK to stringResource(R.string.theme_dark)
            ),
            selected = settings.theme,
            onSelect = {
                onThemeSelected(it)
                openDialog = null
            },
            onDismiss = { openDialog = null }
        )

        null -> Unit
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            content()
        }
    }
}

@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    GazetteDialog(title = title, onDismiss = onDismiss, dismissText = stringResource(R.string.cancel)) {
        Column {
            options.forEach { (value, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelect(value) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = value == selected,
                        onClick = { onSelect(value) },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = MaterialTheme.colorScheme.primary,
                            unselectedColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(label, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
private fun ProfileDialog(
    initialName: String,
    initialEmail: String,
    onSave: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedLabelColor = MaterialTheme.colorScheme.primary
    )
    val canSave = remember(name, email) { name.isNotBlank() && name.length <= 60 }

    GazetteDialog(
        title = stringResource(R.string.manage_profile),
        onDismiss = onDismiss,
        dismissText = stringResource(R.string.cancel),
        confirmText = stringResource(R.string.save),
        onConfirm = { if (canSave) onSave(name, email) }
    ) {
        Column {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text(stringResource(R.string.name), fontSize = 12.sp) },
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                isError = !canSave,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                singleLine = true,
                label = { Text(stringResource(R.string.email), fontSize = 12.sp) },
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = title,
            fontSize = 15.sp,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun AccountSettingsItem(
    @DrawableRes iconRes: Int,
    title: String,
    onClick: () -> Unit,
    value: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = title,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (value != null) {
            Text(
                text = value,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
                modifier = Modifier.padding(end = 8.dp)
            )
        }

        Icon(
            painter = painterResource(id = R.drawable.ic_arrow_right),
            contentDescription = stringResource(R.string.open),
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(18.dp)
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(name = "Light Mode", showBackground = true)
@androidx.compose.ui.tooling.preview.Preview(name = "Dark Mode", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AccountScreenPreview() {
    com.example.thegazette.ui.theme.TheGazetteTheme {
        AccountContent(settings = AppSettings())
    }
}
