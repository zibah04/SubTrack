package com.zee.subtrack

import android.Manifest
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zee.subtrack.data.*
import com.zee.subtrack.reminders.ReminderScheduler
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val Ink = Color(0xFF101827)
private val Ink2 = Color(0xFF1B2940)
private val Violet = Color(0xFF9B87F5)
private val Mint = Color(0xFF66D6B0)
private val Gold = Color(0xFFFFC978)
private val Muted = Color(0xFF8C98AA)
private val Canvas = Color(0xFFF5F6FA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReminderScheduler.createChannel(this)
        setContent { SubTrackApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubTrackApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val dao = remember { SubTrackDatabase.get(context).dao() }
    val people by dao.people().collectAsStateWithLifecycle(emptyList())
    val subscriptions by dao.subscriptions().collectAsStateWithLifecycle(emptyList())
    val memberships by dao.membershipViews().collectAsStateWithLifecycle(emptyList())
    val payments by dao.payments().collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf("") }
    var snack by remember { mutableStateOf("") }
    val snackState = remember { SnackbarHostState() }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val root = JSONObject()
                root.put("format", "SubTrackBackup")
                root.put("version", 1)
                root.put("people", JSONArray().apply { dao.allPeople().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("note", it.note).put("createdAt", it.createdAt)) } })
                root.put("subscriptions", JSONArray().apply { dao.allSubscriptions().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("billingDay", it.billingDay).put("currency", it.currency).put("createdAt", it.createdAt)) } })
                root.put("memberships", JSONArray().apply { dao.allMemberships().forEach { put(JSONObject().put("id", it.id).put("personId", it.personId).put("subscriptionId", it.subscriptionId).put("nextDueDate", it.nextDueDate).put("lastAmount", it.lastAmount).put("active", it.active)) } })
                root.put("payments", JSONArray().apply { dao.allPayments().forEach { put(JSONObject().put("id", it.id).put("membershipId", it.membershipId).put("amount", it.amount).put("months", it.months).put("paidAt", it.paidAt).put("coverageStart", it.coverageStart).put("coverageEnd", it.coverageEnd).put("note", it.note)) } })
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(root.toString(2)) }
            }.onSuccess { snack = "Backup exported" }.onFailure { snack = "Backup failed: ${it.message}" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Cannot read file")
                val root = JSONObject(raw)
                require(root.optString("format") == "SubTrackBackup") { "This is not a SubTrack backup" }
                val ps = root.getJSONArray("people"); val ss = root.getJSONArray("subscriptions"); val ms = root.getJSONArray("memberships"); val hs = root.getJSONArray("payments")
                val peopleData = (0 until ps.length()).map { i -> ps.getJSONObject(i).let { Person(it.getLong("id"), it.getString("name"), it.optString("note"), it.optLong("createdAt")) } }
                val subsData = (0 until ss.length()).map { i -> ss.getJSONObject(i).let { Subscription(it.getLong("id"), it.getString("name"), it.optInt("billingDay", 20), it.optString("currency", "NGN"), it.optLong("createdAt")) } }
                val memberData = (0 until ms.length()).map { i -> ms.getJSONObject(i).let { Membership(it.getLong("id"), it.getLong("personId"), it.getLong("subscriptionId"), it.optLong("nextDueDate"), it.optLong("lastAmount"), it.optBoolean("active", true)) } }
                val paymentData = (0 until hs.length()).map { i -> hs.getJSONObject(i).let { Payment(it.getLong("id"), it.getLong("membershipId"), it.getLong("amount"), it.getInt("months"), it.getLong("paidAt"), it.getLong("coverageStart"), it.getLong("coverageEnd"), it.optString("note")) } }
                dao.clearPayments(); dao.clearMemberships(); dao.clearSubscriptions(); dao.clearPeople()
                if (peopleData.isNotEmpty()) dao.insertPeople(peopleData)
                if (subsData.isNotEmpty()) dao.insertSubscriptions(subsData)
                if (memberData.isNotEmpty()) dao.insertMemberships(memberData)
                if (paymentData.isNotEmpty()) dao.insertPayments(paymentData)
                ReminderScheduler.rescheduleAll(context)
            }.onSuccess { snack = "Backup restored" }.onFailure { snack = "Restore failed: ${it.message}" }
        }
    }
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
    LaunchedEffect(snack) { if (snack.isNotBlank()) { snackState.showSnackbar(snack); snack = "" } }

    MaterialTheme(colorScheme = darkColorScheme(primary = Violet, secondary = Mint, background = Ink, surface = Ink2)) {
        Scaffold(
            containerColor = Canvas,
            snackbarHost = { SnackbarHost(snackState) },
            floatingActionButton = {
                FloatingActionButton(onClick = { dialog = when (tab) { 1 -> "person"; 2 -> "subscription"; else -> "payment" } }, containerColor = Ink, contentColor = Color.White, shape = RoundedCornerShape(18.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add")
                }
            },
            bottomBar = {
                NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                    listOf(Icons.Rounded.SpaceDashboard to "Overview", Icons.Rounded.PeopleAlt to "People", Icons.Rounded.Autorenew to "Plans", Icons.Rounded.ReceiptLong to "History").forEachIndexed { index, pair ->
                        NavigationBarItem(selected = tab == index, onClick = { tab = index }, icon = { Icon(pair.first, null) }, label = { Text(pair.second) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Violet, selectedTextColor = Ink, indicatorColor = Violet.copy(alpha = .13f), unselectedIconColor = Muted, unselectedTextColor = Muted))
                    }
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    0 -> OverviewScreen(people.size, subscriptions.size, memberships, payments.size, onAddPayment = { dialog = "payment" }, onAddPerson = { dialog = "person" }, onExport = { exportLauncher.launch("SubTrack-backup.json") }, onImport = { importLauncher.launch(arrayOf("application/json", "text/*")) })
                    1 -> PeopleScreen(people, memberships)
                    2 -> PlansScreen(subscriptions, memberships)
                    else -> HistoryScreen(payments, memberships)
                }
            }
        }
    }

    when (dialog) {
        "person" -> AddPersonDialog(onDismiss = { dialog = "" }, onSave = { name, note -> scope.launch { dao.insertPerson(Person(name = name.trim(), note = note.trim())); snack = "Member added" }; dialog = "" })
        "subscription" -> AddSubscriptionDialog(onDismiss = { dialog = "" }, onSave = { name, day -> scope.launch { dao.insertSubscription(Subscription(name = name.trim(), billingDay = day)); snack = "Subscription added" }; dialog = "" })
        "payment" -> PaymentDialog(people, subscriptions, onDismiss = { dialog = "" }, onSave = { person, sub, amount, months, date, note ->
            scope.launch {
                var membership = dao.membershipFor(person.id, sub.id)
                if (membership == null) {
                    val newId = dao.insertMembership(Membership(personId = person.id, subscriptionId = sub.id))
                    membership = Membership(id = newId, personId = person.id, subscriptionId = sub.id)
                }
                val paidAt = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val base = if (membership.nextDueDate > paidAt) membership.nextDueDate else paidAt
                val nextDue = addBillingMonths(base, months, sub.billingDay)
                dao.insertPayment(Payment(membershipId = membership.id, amount = kotlin.math.round(amount * 100).toLong(), months = months, paidAt = paidAt, coverageStart = base, coverageEnd = nextDue, note = note.trim()))
                dao.updateMembership(membership.copy(nextDueDate = nextDue, lastAmount = (amount * 100).toLong(), active = true))
                ReminderScheduler.schedule(context, membership.id, "${person.name} · ${sub.name}", nextDue)
                snack = "Payment saved · due ${formatDate(nextDue)}"
            }
            dialog = ""
        })
    }
}

@Composable
private fun BrandHeader(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().background(Ink).padding(horizontal = 22.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(Violet, Color(0xFF6655C8)))), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.AllInclusive, null, tint = Color.White, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-.4).sp)
            Text(subtitle, color = Color(0xFFADB8C9), fontSize = 12.sp)
        }
        Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = .08f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.NotificationsNone, null, tint = Mint)
        }
    }
}

@Composable
private fun OverviewScreen(peopleCount: Int, planCount: Int, memberships: List<MembershipView>, paymentCount: Int, onAddPayment: () -> Unit, onAddPerson: () -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    val today = todayMillis()
    val active = memberships.count { it.membership.nextDueDate > today }
    val dueSoon = memberships.count { it.membership.nextDueDate in today..(today + 3L * 86400000L) }
    val overdue = memberships.count { it.membership.nextDueDate in 1 until today }
    Column(Modifier.fillMaxSize()) {
        BrandHeader("SubTrack", "Your shared subscriptions, under control")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 100.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item {
                Column {
                    Text("YOUR OVERVIEW", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text("Everything in its place.", color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("Active", active.toString(), "Currently covered", Mint, Modifier.weight(1f))
                    MetricCard("Due soon", dueSoon.toString(), "Next 3 days", Gold, Modifier.weight(1f))
                    MetricCard("Overdue", overdue.toString(), "Needs attention", Color(0xFFFF8585), Modifier.weight(1f))
                }
            }
            item {
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Ink, Color(0xFF293858)))).padding(20.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("QUICK ACTION", color = Color(0xFFBFC8D8), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                                Text("Log a payment", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                Text("Keep every month accounted for.", color = Color(0xFFBFC8D8), fontSize = 12.sp)
                            }
                            Icon(Icons.Rounded.ReceiptLong, null, tint = Violet, modifier = Modifier.size(42.dp))
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = onAddPayment, colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = Color.White), shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Record payment", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Upcoming & active", color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${memberships.size} records", color = Muted, fontSize = 12.sp)
                }
            }
            if (memberships.isEmpty()) item { EmptyCard("Your dashboard is ready", "Add a member and a subscription, then record their first payment.", Icons.Rounded.AutoAwesome) }
            items(memberships.sortedBy { it.membership.nextDueDate }) { MembershipCard(it) }
            item {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(16.dp)) {
                    Text("Your data, your control", color = Ink, fontWeight = FontWeight.Bold)
                    Text("Export a backup before changing phones, or restore a previous SubTrack backup.", color = Muted, fontSize = 11.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("Export", fontSize = 12.sp) }
                        OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Icon(Icons.Rounded.FileDownload, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text("Restore", fontSize = 12.sp) }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SmallInfo("$peopleCount", "Members", Icons.Rounded.PeopleAlt, Modifier.weight(1f))
                    SmallInfo("$planCount", "Plans", Icons.Rounded.Autorenew, Modifier.weight(1f))
                    SmallInfo("$paymentCount", "Payments", Icons.Rounded.ReceiptLong, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, hint: String, accent: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(12.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(accent))
        Spacer(Modifier.height(10.dp)); Text(value, color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Text(hint, color = Muted, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MembershipCard(view: MembershipView) {
    val due = view.membership.nextDueDate
    val today = todayMillis()
    val status = when { due < today -> "Overdue"; due <= today + 3L * 86400000L -> "Due soon"; else -> "Active" }
    val tint = when (status) { "Overdue" -> Color(0xFFFFE5E5); "Due soon" -> Color(0xFFFFF1D9); else -> Color(0xFFE0F7EF) }
    val fg = when (status) { "Overdue" -> Color(0xFFB94B4B); "Due soon" -> Color(0xFF9A6A19); else -> Color(0xFF218565) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Violet.copy(alpha = .12f)), contentAlignment = Alignment.Center) {
            Text(view.personName.take(1).uppercase(), color = Violet, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(view.personName, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(view.subscriptionName, color = Muted, fontSize = 12.sp)
            Text(if (due > 0) "Next payment · ${formatDate(due)}" else "No payment recorded", color = Ink2, fontSize = 11.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Box(Modifier.clip(CircleShape).background(tint).padding(horizontal = 9.dp, vertical = 5.dp)) { Text(status, color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(5.dp)); Text(formatMoney(view.membership.lastAmount, view.currency), color = Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SmallInfo(value: String, label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(15.dp)).background(Color.White).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Violet, modifier = Modifier.size(19.dp)); Spacer(Modifier.width(8.dp))
        Column { Text(value, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text(label, color = Muted, fontSize = 10.sp) }
    }
}

@Composable
private fun EmptyCard(title: String, body: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Violet, modifier = Modifier.size(34.dp)); Spacer(Modifier.height(10.dp))
        Text(title, color = Ink, fontWeight = FontWeight.Bold); Text(body, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun PageTitle(title: String, subtitle: String) {
    BrandHeader(title, subtitle)
}

@Composable
private fun PeopleScreen(people: List<Person>, memberships: List<MembershipView>) {
    Column(Modifier.fillMaxSize()) {
        PageTitle("People", "The people sharing each subscription")
        if (people.isEmpty()) EmptyCard("No members yet", "Tap + to add your first person.", Icons.Rounded.PeopleAlt)
        else LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 90.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(people) { person ->
                val count = memberships.count { it.membership.personId == person.id }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Violet.copy(alpha = .12f)), contentAlignment = Alignment.Center) { Text(person.name.take(1).uppercase(), color = Violet, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(person.name, color = Ink, fontWeight = FontWeight.Bold); Text(if (person.note.isBlank()) "$count subscription records" else person.note, color = Muted, fontSize = 12.sp) }
                    Icon(Icons.Rounded.ChevronRight, null, tint = Muted)
                }
            }
        }
    }
}

@Composable
private fun PlansScreen(plans: List<Subscription>, memberships: List<MembershipView>) {
    Column(Modifier.fillMaxSize()) {
        PageTitle("Subscriptions", "Independent billing cycles for every plan")
        if (plans.isEmpty()) EmptyCard("No subscriptions yet", "Tap + to create Spotify or another shared plan.", Icons.Rounded.Autorenew)
        else LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 90.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(plans) { plan ->
                val count = memberships.count { it.membership.subscriptionId == plan.id }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Mint.copy(alpha = .18f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Autorenew, null, tint = Color(0xFF218565)) }
                    Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(plan.name, color = Ink, fontWeight = FontWeight.Bold); Text("Bills on the ${ordinal(plan.billingDay)} · $count members", color = Muted, fontSize = 12.sp) }
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(payments: List<Payment>, memberships: List<MembershipView>) {
    Column(Modifier.fillMaxSize()) {
        PageTitle("Payment history", "A clear record of every payment")
        if (payments.isEmpty()) EmptyCard("No payments recorded", "Your saved transactions will appear here.", Icons.Rounded.ReceiptLong)
        else LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 90.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(payments) { payment ->
                val member = memberships.firstOrNull { it.membership.id == payment.membershipId }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Mint.copy(alpha = .16f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Check, null, tint = Color(0xFF218565)) }
                    Spacer(Modifier.width(11.dp)); Column(Modifier.weight(1f)) { Text(member?.personName ?: "Member", color = Ink, fontWeight = FontWeight.Bold); Text("${member?.subscriptionName ?: "Subscription"} · ${payment.months} month(s)", color = Muted, fontSize = 11.sp); Text("Paid ${formatDate(payment.paidAt)}", color = Muted, fontSize = 10.sp) }
                    Text(formatMoney(payment.amount, member?.currency ?: "NGN"), color = Ink, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

private fun ordinal(day: Int): String = when { day % 100 in 11..13 -> "${day}th"; day % 10 == 1 -> "${day}st"; day % 10 == 2 -> "${day}nd"; day % 10 == 3 -> "${day}rd"; else -> "${day}th" }

@Composable
private fun Field(value: String, onValue: (String) -> Unit, label: String, modifier: Modifier = Modifier, singleLine: Boolean = true) {
    OutlinedTextField(value, onValue, label = { Text(label) }, modifier = modifier.fillMaxWidth(), singleLine = singleLine, shape = RoundedCornerShape(14.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Violet, focusedLabelColor = Violet))
}

@Composable
private fun DialogShell(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title, color = Ink, fontWeight = FontWeight.Bold) }, text = { Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) }, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }, containerColor = Color.White, shape = RoundedCornerShape(24.dp))
}

@Composable
private fun AddPersonDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }
    DialogShell("Add a member", onDismiss) {
        Field(name, { name = it }, "Full name")
        Field(note, { note = it }, "Note (optional)")
        Button(onClick = { if (name.isNotBlank()) onSave(name, note) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) { Text("Save member") }
    }
}

@Composable
private fun AddSubscriptionDialog(onDismiss: () -> Unit, onSave: (String, Int) -> Unit) {
    var name by remember { mutableStateOf("") }; var day by remember { mutableStateOf("20") }
    DialogShell("Create subscription", onDismiss) {
        Field(name, { name = it }, "Subscription name (e.g. Spotify Family)")
        Field(day, { day = it.filter(Char::isDigit).take(2) }, "Monthly billing day (1–28 recommended)")
        Text("The billing day anchors monthly expiry calculations and reminders.", color = Muted, fontSize = 11.sp)
        Button(onClick = { val d = day.toIntOrNull() ?: 20; if (name.isNotBlank() && d in 1..31) onSave(name, d) }, enabled = name.isNotBlank() && (day.toIntOrNull() ?: 0) in 1..31, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) { Text("Save subscription") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PaymentDialog(people: List<Person>, plans: List<Subscription>, onDismiss: () -> Unit, onSave: (Person, Subscription, Double, Int, LocalDate, String) -> Unit) {
    var person by remember { mutableStateOf<Person?>(null) }; var plan by remember { mutableStateOf<Subscription?>(null) }
    var amount by remember { mutableStateOf("") }; var months by remember { mutableStateOf("1") }
    var dateText by remember { mutableStateOf(LocalDate.now().toString()) }; var note by remember { mutableStateOf("") }
    var peopleExpanded by remember { mutableStateOf(false) }; var plansExpanded by remember { mutableStateOf(false) }
    val date = runCatching { LocalDate.parse(dateText) }.getOrNull()
    DialogShell("Record a payment", onDismiss) {
        if (people.isEmpty() || plans.isEmpty()) {
            Text("Add at least one member and one subscription before recording a payment.", color = Muted)
        } else {
            ExposedDropdownMenuBox(expanded = peopleExpanded, onExpandedChange = { peopleExpanded = it }) {
                OutlinedTextField(person?.name ?: "Choose member", {}, readOnly = true, label = { Text("Member") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(peopleExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                ExposedDropdownMenu(expanded = peopleExpanded, onDismissRequest = { peopleExpanded = false }) { people.forEach { p -> DropdownMenuItem(text = { Text(p.name) }, onClick = { person = p; peopleExpanded = false }) } }
            }
            ExposedDropdownMenuBox(expanded = plansExpanded, onExpandedChange = { plansExpanded = it }) {
                OutlinedTextField(plan?.name ?: "Choose subscription", {}, readOnly = true, label = { Text("Subscription") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(plansExpanded) }, modifier = Modifier.menuAnchor().fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                ExposedDropdownMenu(expanded = plansExpanded, onDismissRequest = { plansExpanded = false }) { plans.forEach { p -> DropdownMenuItem(text = { Text(p.name) }, onClick = { plan = p; plansExpanded = false }) } }
            }
            Field(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(12) }, "Amount paid (₦)")
            Field(months, { months = it.filter(Char::isDigit).take(2) }, "Number of months")
            Field(dateText, { dateText = it }, "Payment date (YYYY-MM-DD)")
            Field(note, { note = it }, "Note (optional)")
            Text("Early payments extend from the current expiry date. Each member-plan pair has its own independent record.", color = Muted, fontSize = 11.sp)
            Button(onClick = { val a = amount.toDoubleOrNull(); val m = months.toIntOrNull(); if (person != null && plan != null && a != null && a > 0 && m != null && m in 1..60 && date != null) onSave(person!!, plan!!, a, m, date, note) }, enabled = person != null && plan != null && (amount.toDoubleOrNull() ?: 0.0) > 0 && (months.toIntOrNull() ?: 0) in 1..60 && date != null, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(13.dp)) { Text("Save payment") }
        }
    }
}
