package io.github.bakil309275.alaisai.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.bakil309275.alaisai.AppViewModel
import io.github.bakil309275.alaisai.BuildConfig

@Composable
fun AccountScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val u = vm.user
    var askDelete by remember { mutableStateOf(false) }
    val open = { page: String -> ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.SITE_BASE + page))) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Panel {
            Text(u?.name ?: "", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Text("رقم المحفظة: ${u?.id ?: ""}")
            if (!u?.email.isNullOrBlank()) Text(u!!.email, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (vm.emailUnverified) Text("بريدك غير مؤكَّد بعد. أكّده من تطبيق الويب (رمز وصل إلى بريدك).", color = MaterialTheme.colorScheme.secondary)
        }
        Panel {
            Text("القانوني والخصوصية", style = MaterialTheme.typography.titleSmall)
            OutlinedButton({ open("privacy.html") }, Modifier.fillMaxWidth()) { Text("سياسة الخصوصية") }
            OutlinedButton({ open("terms.html") }, Modifier.fillMaxWidth()) { Text("الشروط والأحكام") }
            OutlinedButton({ open("delete-account.html") }, Modifier.fillMaxWidth()) { Text("صفحة حذف الحساب") }
        }
        Button(onClick = { vm.logout() }, modifier = Modifier.fillMaxWidth()) { Text("تسجيل الخروج") }
        Button(
            onClick = { askDelete = true }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) { Text("🗑 حذف حسابي نهائياً") }
        Text("الإصدار ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (askDelete) DeleteDialog(onCancel = { askDelete = false }, onConfirm = { pw -> askDelete = false; vm.deleteAccount(pw) {} })
}

@Composable
private fun DeleteDialog(onCancel: () -> Unit, onConfirm: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("حذف الحساب نهائياً") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("يُحذف حسابك مع منشوراتك ومحفظتك ورصيدك وبياناتك من الخادم. لا يمكن التراجع ولا يُسترد الرصيد.")
                OutlinedTextField(pw, { pw = it }, label = { Text("كلمة المرور للتأكيد") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(pw) }, enabled = pw.isNotEmpty()) { Text("حذف نهائياً", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onCancel) { Text("إلغاء") } },
    )
}
