package io.github.bakil309275.alaisai.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.bakil309275.alaisai.AppViewModel
import io.github.bakil309275.alaisai.data.LedgerRow
import kotlinx.coroutines.launch

private fun kindLabel(k: String) = when (k) {
    "redeem" -> "شحن كرت"
    "xfer_in" -> "تحويل مستلم"
    "xfer_out" -> "تحويل مرسل"
    "gift_in" -> "هدية مستلمة"
    "gift_out" -> "هدية مرسلة"
    "spend" -> "شراء"
    "reward" -> "مكافأة"
    "adjust" -> "تعديل من الإدارة"
    "payout" -> "سحب"
    else -> k
}

@Composable
fun WalletScreen(vm: AppViewModel) {
    val w = vm.wallet
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Panel(Modifier.padding(top = 10.dp)) {
                Text("رصيدك", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(w.wallet?.bal ?: 0.0), style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
                Text("رقم محفظتك: ${vm.user?.id ?: ""}", style = MaterialTheme.typography.labelMedium)
                w.wallet?.let { Text("إجمالي أرباحك كصانع محتوى: ${money(it.earn)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        if (w.error != null) item { ErrorBox(w.error) { vm.loadWallet() } }
        item { RedeemPanel(vm) }
        item { TransferPanel(vm) }
        item { Text("آخر الحركات", style = MaterialTheme.typography.titleMedium) }
        if (w.loading && w.wallet == null) item { Loading() }
        val rows = w.wallet?.ledger.orEmpty()
        if (rows.isEmpty() && !w.loading) item { Text("لا حركات بعد.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(rows, key = { it.id }) { LedgerItem(it) }
        item { TextButton(onClick = { vm.loadWallet() }, modifier = Modifier.fillMaxWidth()) { Text("تحديث") } }
    }
}

@Composable
private fun LedgerItem(r: LedgerRow) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(kindLabel(r.kind))
            Text(listOf(formatTime(r.ts), r.meta).filter { it.isNotBlank() }.joinToString(" • "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val v = r.bal
        Text((if (v > 0) "+" else "") + money(v), color = if (v >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
    }
    HorizontalDivider()
}

@Composable
private fun RedeemPanel(vm: AppViewModel) {
    var pin by rememberSaveable { mutableStateOf("") }
    Panel {
        Text("شحن بكرت", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            pin, { pin = it.filter(Char::isDigit).take(9) }, label = { Text("رقم الكرت (9 أرقام)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )
        Button(onClick = { vm.redeem(pin) { pin = "" } }, enabled = pin.length == 9, modifier = Modifier.fillMaxWidth()) { Text("شحن") }
    }
}

@Composable
private fun TransferPanel(vm: AppViewModel) {
    var to by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Pair<Long, String>?>(null) }
    val scope = rememberCoroutineScope()
    val toId = to.toLongOrNull()
    val amt = amount.replace(',', '.').toDoubleOrNull()

    Panel {
        Text("تحويل إلى محفظة أخرى", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            to, { to = it.filter(Char::isDigit).take(12) }, label = { Text("رقم محفظة المستلم") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            amount, { amount = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(8) }, label = { Text("المبلغ بالدولار (من 0.10)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { scope.launch { val n = vm.lookup(toId!!); if (n != null) confirm = toId to n } },
            enabled = toId != null && toId > 0 && amt != null && amt >= 0.10,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("متابعة") }
    }

    confirm?.let { (id, name) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("تأكيد التحويل") },
            text = { Text("تحويل ${money(amt ?: 0.0)} إلى $name (محفظة $id)؟ لا يمكن التراجع.") },
            confirmButton = { TextButton(onClick = { val a = amt ?: return@TextButton; confirm = null; vm.transfer(id, a) { to = ""; amount = "" } }) { Text("تحويل") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("إلغاء") } },
        )
    }
}
