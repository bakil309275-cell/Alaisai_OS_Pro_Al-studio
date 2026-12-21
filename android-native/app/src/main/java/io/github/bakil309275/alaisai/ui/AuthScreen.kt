package io.github.bakil309275.alaisai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.bakil309275.alaisai.AppViewModel

@Composable
fun AuthScreen(vm: AppViewModel) {
    val ui = vm.auth
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("العيسائي برو", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
        Text("منصتك الأولى للتطبيقات والمجتمع والمحفظة", color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (ui.challenge != null) DeviceCheck(vm) else LoginForm(vm)

        ui.info?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
        ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (ui.loading) Loading()
    }
}

@Composable
private fun LoginForm(vm: AppViewModel) {
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var ident by rememberSaveable { mutableStateOf("") }
    var pw by rememberSaveable { mutableStateOf("") }
    val busy = vm.auth.loading

    Panel {
        Text(if (register) "إنشاء حساب" else "تسجيل الدخول", style = MaterialTheme.typography.titleMedium)
        if (register) OutlinedTextField(name, { name = it }, label = { Text("الاسم المعروض") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            ident, { ident = it }, label = { Text("البريد الإلكتروني أو المعرّف") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            pw, { pw = it }, label = { Text(if (register) "كلمة المرور (8 أحرف فأكثر)" else "كلمة المرور") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { if (register) vm.register(name, ident, pw) else vm.login(ident, pw) },
            enabled = !busy && ident.isNotBlank() && pw.isNotEmpty() && (!register || name.trim().length >= 2),
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (register) "إنشاء الحساب" else "دخول") }
        TextButton(onClick = { register = !register }) { Text(if (register) "لدي حساب، تسجيل الدخول" else "ليس لدي حساب، إنشاء حساب") }
    }
}

@Composable
private fun DeviceCheck(vm: AppViewModel) {
    val c = vm.auth.challenge ?: return
    var code by rememberSaveable { mutableStateOf("") }
    Panel {
        Text("تحقق من الجهاز الجديد", style = MaterialTheme.typography.titleMedium)
        Text("لحماية حسابك نتحقق عند الدخول من جهاز جديد. اطلب رمزاً ثم أدخله.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (c.hasEmail) OutlinedButton(onClick = { vm.requestCode("email") }, enabled = !vm.auth.loading) { Text("بالبريد ${c.emailMask}") }
            if (c.hasPhone) OutlinedButton(onClick = { vm.requestCode("sms") }, enabled = !vm.auth.loading) { Text("بالرسالة ${c.phoneMask}") }
        }
        OutlinedTextField(
            code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("الرمز (6 أرقام)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { vm.verifyCode(code) }, enabled = !vm.auth.loading && code.length == 6, modifier = Modifier.fillMaxWidth()) { Text("تأكيد") }
        TextButton(onClick = { vm.cancelChallenge() }) { Text("رجوع") }
    }
}
