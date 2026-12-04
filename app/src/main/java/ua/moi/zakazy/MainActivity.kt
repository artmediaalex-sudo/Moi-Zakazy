package ua.moi.zakazy

import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private val Red = Color(0xFFFF343B)
private val Green = Color(0xFF25C46A)
private val Orange = Color(0xFFDA7A42)
private val NeonBlue = Color(0xFF39BDF8)
private val DeepBlue = Color(0xFF075B91)
private val Carbon = Color(0xFF070B12)
private val Panel = Color(0xFF101A29)
private val PanelRaised = Color(0xFF1A2A3D)
private val Silver = Color(0xFFEAF5FF)
private val Muted = Color(0xFF8FA8BF)
private val BrandScheme = darkColorScheme(
    primary = NeonBlue, onPrimary = Color(0xFF04111C),
    secondary = NeonBlue, onSecondary = Color(0xFF061522),
    tertiary = Orange, background = Carbon, onBackground = Silver,
    surface = Panel, onSurface = Silver, surfaceVariant = PanelRaised,
    onSurfaceVariant = Muted, outline = Color(0xFF367CA5),
    error = Red, onError = Color.White
)
private fun today() = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())

data class Order(
    val id: Long = System.currentTimeMillis(),
    val date: String = today(),
    val city: String = "",
    val region: String = "",
    val branch: String = "",
    val surname: String = "",
    val firstName: String = "",
    val middleName: String = "",
    val phone: String = "",
    val amount: String = "",
    val deliveryCost: String = "",
    val raw: String = "",
    val isCod: Boolean = false,
    val isPaid: Boolean = false,
    val myDelivery: Boolean = false,
    val products: List<String> = emptyList()
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("date", date); put("city", city); put("region", region)
        put("branch", branch); put("surname", surname); put("firstName", firstName)
        put("middleName", middleName); put("phone", phone); put("amount", amount)
        put("deliveryCost", deliveryCost); put("raw", raw); put("isCod", isCod)
        put("isPaid", isPaid); put("myDelivery", myDelivery)
        put("products", JSONArray(products))
    }
    companion object {
        fun fromJson(o: JSONObject) = Order(
            id=o.optLong("id", System.currentTimeMillis()), date=o.optString("date", today()),
            city=o.optString("city"), region=o.optString("region"), branch=o.optString("branch"),
            surname=o.optString("surname"), firstName=o.optString("firstName"),
            middleName=o.optString("middleName"), phone=o.optString("phone"),
            amount=o.optString("amount"), deliveryCost=o.optString("deliveryCost"),
            raw=o.optString("raw"), isCod=o.optBoolean("isCod"),
            isPaid=o.optBoolean("isPaid"), myDelivery=o.optBoolean("myDelivery"),
            products=(0 until (o.optJSONArray("products")?.length() ?: 0)).map { o.optJSONArray("products")!!.optString(it) }
        )
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(7,11,18)
        window.navigationBarColor = android.graphics.Color.rgb(7,11,18)
        window.decorView.systemUiVisibility = 0
        setContent { MaterialTheme(colorScheme = BrandScheme) { OrdersApp() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun OrdersApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("orders", 0) }
    var orders by remember {
        mutableStateOf(runCatching {
            val arr = JSONArray(prefs.getString("items", "[]"))
            (0 until arr.length()).map { Order.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList()))
    }
    fun persist(list: List<Order>) {
        orders = list
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs.edit().putString("items", arr.toString()).apply()
    }
    var selectedDate by remember { mutableStateOf(today()) }
    var showEditor by remember { mutableStateOf(false) }
    var editingOrder by remember { mutableStateOf<Order?>(null) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var viewer by remember { mutableStateOf(false) }
    val flipRotation = remember { Animatable(0f) }
    val flipScope = rememberCoroutineScope()
    var flipForward by remember { mutableStateOf(true) }
    var isFlipping by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var completedDates by remember {
        mutableStateOf(prefs.getStringSet("completed_dates", emptySet())?.toSet() ?: emptySet())
    }
    var showFinishDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    val dates = orders.map { it.date }.distinct().sortedDescending()
    val dateOrders = orders.filter { it.date == selectedDate }.sortedBy { it.id }
    val current = dateOrders
        .filter { search.isBlank() || listOf(it.city,it.surname,it.firstName,it.phone).any { s -> s.contains(search,true) } }
        .sortedBy { it.id }

    fun flipTo(nextIndex: Int) {
        if (isFlipping || nextIndex !in current.indices || nextIndex == pageIndex) return
        flipForward = nextIndex > pageIndex
        val edgeAngle = if (flipForward) -82f else 82f
        isFlipping = true
        flipScope.launch {
            flipRotation.animateTo(edgeAngle, animationSpec = tween(190))
            pageIndex = nextIndex
            flipRotation.snapTo(-edgeAngle)
            flipRotation.animateTo(0f, animationSpec = tween(230))
            isFlipping = false
        }
    }

    Scaffold(
        containerColor = Carbon,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Carbon, titleContentColor = Silver, navigationIconContentColor = Silver, actionIconContentColor = Red),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = "Логотип TAD AUTO",
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            if (viewer) "TAD AUTO  /  ЗАКАЗ" else "TAD AUTO",
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.4.sp
                        )
                    }
                },
                navigationIcon = { if (viewer) IconButton(onClick={viewer=false}) { Icon(Icons.Default.ArrowBack, null) } },
                actions = { if (!viewer) IconButton(onClick={showEditor=true}) { Icon(Icons.Default.Add, "Добавить") } }
            )
        },
        floatingActionButton = { if (!viewer) FloatingActionButton(onClick={showEditor=true}, containerColor=NeonBlue, contentColor=Color(0xFF04111C), elevation=FloatingActionButtonDefaults.elevation(defaultElevation=10.dp, pressedElevation=16.dp)) { Icon(Icons.Default.Add, "Добавить заказ") } }
    ) { padding ->
        if (viewer && current.isNotEmpty()) {
            val safeIndex = pageIndex.coerceIn(0, current.lastIndex)
            val order = current[safeIndex]
            Column(
                Modifier.fillMaxSize().padding(padding).padding(18.dp)
                    .graphicsLayer {
                        rotationY = flipRotation.value
                        cameraDistance = 28f * density
                        transformOrigin = TransformOrigin(if (flipForward) 0f else 1f, 0.5f)
                    }
                    .pointerInput(current, safeIndex, isFlipping) {
                        var total = 0f
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { _, drag -> total += drag },
                            onDragEnd = {
                                if (total < -60) flipTo((pageIndex + 1).coerceAtMost(current.lastIndex))
                                if (total > 60) flipTo((pageIndex - 1).coerceAtLeast(0))
                                total = 0f
                            }
                        )
                    },
                verticalArrangement=Arrangement.spacedBy(16.dp)
            ) {
                Text("${order.date}  •  ЗАКАЗ ${safeIndex+1} ИЗ ${current.size}", color=Muted, fontSize=14.sp, fontWeight=FontWeight.SemiBold)
                Text(order.city + if (order.region.isNotBlank()) " (" + order.region + ")" else "", fontSize=32.sp, fontWeight=FontWeight.Bold)
                Text("НП ${order.branch.ifBlank { "—" }}", fontSize=22.sp)
                HorizontalDivider(color=Color(0xFF394657))
                Text(listOf(order.surname,order.firstName).filter{it.isNotBlank()}.joinToString(" ").ifBlank{"Получатель не указан"}, fontSize=26.sp, fontWeight=FontWeight.SemiBold)
                Text(order.phone.ifBlank{"Телефон не указан"}, fontSize=24.sp)
                HorizontalDivider()
                if (order.amount.isNotBlank()) Text("Сумма заказа: ${order.amount} грн", fontSize=24.sp)
                if (order.products.isNotEmpty()) {
                    Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
                        Text("СОСТАВ ЗАКАЗА", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                        order.products.forEachIndexed { i, product -> Text("${i + 1}. $product", color=Silver, fontSize=12.sp, lineHeight=15.sp) }
                    }
                }
                IconButton(onClick={editingOrder=order}, modifier=Modifier.align(Alignment.End).size(28.dp)) { Icon(Icons.Default.Edit, contentDescription="Редактировать заказ", tint=Red, modifier=Modifier.size(16.dp)) }
                PaymentButtons(order, compact=true) { updated -> persist(orders.map { if(it.id==order.id) updated else it }) }
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick={ flipTo((pageIndex-1).coerceAtLeast(0)) }, enabled=!isFlipping && pageIndex>0) { Icon(Icons.Default.ArrowBack,null) }
                    Text("Листай влево / вправо", color=Muted, fontSize=13.sp)
                    IconButton(onClick={ flipTo((pageIndex+1).coerceAtMost(current.lastIndex)) }, enabled=!isFlipping && pageIndex<current.lastIndex) { Icon(Icons.Default.ArrowForward,null) }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal=16.dp)) {
                val heroShape = RoundedCornerShape(22.dp)
                Box(
                    Modifier.fillMaxWidth().padding(top=10.dp, bottom=14.dp)
                        .shadow(14.dp, heroShape)
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(Color(0xFF1D4663), Color(0xFF10263A), Color(0xFF091522))
                            ), heroShape
                        )
                        .border(1.dp, Color(0xFF3E9BC5).copy(alpha=0.8f), heroShape)
                        .padding(horizontal=16.dp, vertical=17.dp)
                ) {
                    Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(13.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = "TAD AUTO",
                            modifier = Modifier.size(54.dp)
                        )
                        Column(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(3.dp)) {
                            Text("TAD AUTO", color=Silver, fontSize=20.sp, fontWeight=FontWeight.Black, letterSpacing=2.sp)
                            Text("ЖУРНАЛ ОТПРАВОК", color=Color(0xFF8EDFFF), fontSize=10.sp, fontWeight=FontWeight.Bold, letterSpacing=1.8.sp)
                            Text("Управление заказами", color=Muted, fontSize=11.sp)
                        }
                        Column(horizontalAlignment=Alignment.End) {
                            Text("${current.size}", color=Color(0xFF8EDFFF), fontSize=27.sp, fontWeight=FontWeight.Black)
                            Text("ЗАКАЗОВ", color=Muted, fontSize=9.sp, fontWeight=FontWeight.Bold, letterSpacing=1.sp)
                        }
                    }
                }
                Text("ПАПКА ОТПРАВКИ", color=Color(0xFF8EDFFF), fontSize=10.sp, fontWeight=FontWeight.Black, letterSpacing=1.5.sp,
                    modifier=Modifier.padding(start=4.dp, bottom=7.dp))
                var dateText by remember(selectedDate) { mutableStateOf(selectedDate) }
                Column(
                    Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp))
                        .border(1.dp, Color(0xFF29445D), RoundedCornerShape(18.dp)).padding(12.dp),
                    verticalArrangement=Arrangement.spacedBy(9.dp)
                ) {
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp), verticalAlignment=Alignment.CenterVertically) {
                        OutlinedTextField(dateText, {dateText=it; selectedDate=it}, label={Text("Дата отправки")},
                            modifier=Modifier.weight(1f), singleLine=true, shape=RoundedCornerShape(13.dp))
                        if (dates.isNotEmpty()) {
                            var expanded by remember { mutableStateOf(false) }
                            Box {
                                OutlinedButton(onClick={expanded=true}, shape=RoundedCornerShape(13.dp),
                                    border=BorderStroke(1.dp, Color(0xFF3D8DB7))) { Text("АРХИВ", fontWeight=FontWeight.Bold) }
                                DropdownMenu(expanded, {expanded=false}) {
                                    dates.forEach { d -> DropdownMenuItem(text={Text(d)}, onClick={dateText=d; selectedDate=d; expanded=false}) }
                                }
                            }
                        }
                    }
                    OutlinedTextField(search, {search=it}, modifier=Modifier.fillMaxWidth(),
                        leadingIcon={Icon(Icons.Default.Search,null, tint=NeonBlue)},
                        placeholder={Text("Поиск: фамилия, город или телефон")}, singleLine=true,
                        shape=RoundedCornerShape(13.dp))
                }
                Row(Modifier.fillMaxWidth().padding(top=14.dp, bottom=10.dp),
                    horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                    Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
                        Text("ЗАКАЗЫ ЗА ДЕНЬ", color=Muted, fontSize=10.sp, fontWeight=FontWeight.Bold, letterSpacing=1.4.sp)
                        Text("${current.size} заказов", color=Silver, fontWeight=FontWeight.Black, fontSize=23.sp)
                    }
                    TextButton(onClick={viewer=true; pageIndex=0}, enabled=current.isNotEmpty()) {
                        Text("ЛИСТАТЬ  ›", color=NeonBlue, fontWeight=FontWeight.Black)
                    }
                }
                if (selectedDate in completedDates) {
                    GlossyActionButton("ДЕНЬ ЗАВЕРШЁН  •  ПОСМОТРЕТЬ ОТЧЁТ", Green, Modifier.fillMaxWidth()) { showReportDialog=true }
                } else {
                    GlossyActionButton("ЗАВЕРШИТЬ ДЕНЬ", NeonBlue, Modifier.fillMaxWidth().padding(bottom=10.dp), enabled=dateOrders.isNotEmpty()) { showFinishDialog=true }
                }
                if (current.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center) {
                        Text("На эту дату заказов пока нет.\nНажми + чтобы добавить первый заказ.", color=Color.Gray)
                    }
                } else {
                    LazyColumn(verticalArrangement=Arrangement.spacedBy(10.dp), contentPadding=PaddingValues(bottom=90.dp)) {
                        itemsIndexed(current, key={_,it->it.id}) { index, order ->
                            var menuExpanded by remember(order.id) { mutableStateOf(false) }
                            Box {
                                PremiumOrderCard(
                                    order = order,
                                    index = index,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = { pageIndex=index; viewer=true },
                                    onLongClick = { menuExpanded=true }
                                )
                                DropdownMenu(expanded=menuExpanded, onDismissRequest={menuExpanded=false}) {
                                    DropdownMenuItem(
                                        text={Text("Удалить заказ", color=Red)},
                                        onClick={
                                            menuExpanded=false
                                            persist(orders.filterNot { it.id==order.id })
                                        },
                                        leadingIcon={Icon(Icons.Default.Delete, contentDescription=null, tint=Red)}
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showFinishDialog) {
        val codCount = dateOrders.count { it.isCod }
        val paidCount = dateOrders.count { it.isPaid }
        AlertDialog(
            containerColor = Panel,
            titleContentColor = Silver,
            textContentColor = Silver,
            onDismissRequest = { showFinishDialog = false },
            title = { Text("ЗАВЕРШИТЬ ДЕНЬ?", fontWeight = FontWeight.Black) },
            text = { Text("Дата: $selectedDate\\nВсего заказов: ${dateOrders.size}\\nНаложенный платёж: $codCount\\nОплачено: $paidCount\\n\\nЗаказы останутся в журнале. Итог дня сохранится в архиве.") },
            confirmButton = {
                Button(onClick = {
                    completedDates = completedDates + selectedDate
                    prefs.edit().putStringSet("completed_dates", completedDates).apply()
                    showFinishDialog = false
                    showReportDialog = true
                }, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Завершить") }
            },
            dismissButton = { TextButton(onClick = { showFinishDialog = false }) { Text("Отмена") } }
        )
    }
    if (showReportDialog) {
        val codCount = dateOrders.count { it.isCod }
        val paidCount = dateOrders.count { it.isPaid }
        AlertDialog(
            containerColor = Panel,
            titleContentColor = Silver,
            textContentColor = Silver,
            onDismissRequest = { showReportDialog = false },
            title = { Text("ИТОГИ ЗА $selectedDate", fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("ВСЕГО ЗАКАЗОВ     ${dateOrders.size}", color = Silver, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("НАЛОЖЕННЫЙ ПЛАТЁЖ     $codCount", color = Red, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("ОПЛАЧЕНО     $paidCount", color = Silver, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Отчёт сохранён. Заказы доступны в журнале.", color = Muted, fontSize = 12.sp)
                }
            },
            confirmButton = { Button(onClick = { showReportDialog = false }, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("Готово") } }
        )
    }
    if (showEditor) {
        OrderEditor(
            initial=Order(date=selectedDate),
            knownOrders=orders,
            onDismiss={showEditor=false},
            onSave={order -> persist(orders + order); selectedDate=order.date; showEditor=false}
        )
    }
    editingOrder?.let { existing ->
        OrderEditor(
            initial=existing,
            knownOrders=orders,
            isEditing=true,
            onDismiss={editingOrder=null},
            onSave={updated -> persist(orders.map { if(it.id==existing.id) updated.copy(id=existing.id) else it }); editingOrder=null}
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PremiumOrderCard(
    order: Order,
    index: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val recipient = listOf(order.surname, order.firstName).filter { it.isNotBlank() }.joinToString(" ")
    Box(
        modifier = modifier
            .shadow(18.dp, shape)
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFF7CE1FF), Color(0xFF174C70), Color(0xFF081522), Color(0xFF4CBCEB))
                ), shape
            )
            .border(
                1.2.dp,
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFFD2F6FF), Color(0xFF3C9CC8), Color(0xFF152C40))
                ),
                shape
            )
            .padding(1.5.dp)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color(0xFF263C52), Color(0xFF101C2B), Color(0xFF080F19))
                ), shape
            )
            .combinedClickable(onClick=onClick, onLongClick=onLongClick)
            .padding(horizontal=15.dp, vertical=14.dp)
    ) {
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(48.dp)
                        .shadow(9.dp, RoundedCornerShape(14.dp))
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                listOf(Color(0xFFB7F0FF), Color(0xFF36B9F0), Color(0xFF07517E))
                            ), RoundedCornerShape(14.dp)
                        )
                        .border(1.dp, Color(0xFFE0FAFF).copy(alpha=0.85f), RoundedCornerShape(14.dp)),
                    contentAlignment=Alignment.Center
                ) {
                    Text("${index + 1}", color=Color(0xFF061522), fontWeight=FontWeight.Black, fontSize=21.sp)
                }
                Column(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(3.dp)) {
                    Text("ЗАКАЗ №${index + 1}", color=Silver, fontWeight=FontWeight.Black, fontSize=16.sp, letterSpacing=1.2.sp)
                    Text(order.city.ifBlank { "ГОРОД НЕ УКАЗАН" }, color=Color(0xFF9DDDF5), fontWeight=FontWeight.Bold, fontSize=12.sp, letterSpacing=0.6.sp, maxLines=1)
                    Text(recipient.ifBlank { "Получатель не указан" }, color=Muted, fontSize=11.sp, maxLines=1)
                }
                Icon(Icons.Default.ArrowForward, contentDescription=null, tint=Color(0xFF8DE4FF), modifier=Modifier.size(23.dp))
            }
            Box(
                Modifier.fillMaxWidth().height(1.dp).background(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(
                        listOf(Color.Transparent, Color(0xFF68D6FF).copy(alpha=0.75f), Color.Transparent)
                    )
                )
            )
            Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.SpaceBetween) {
                Text(
                    "НП: ${order.branch.ifBlank { "—" }}",
                    color=Silver.copy(alpha=0.92f),
                    fontSize=11.sp,
                    fontWeight=FontWeight.SemiBold
                )
                if (order.amount.isNotBlank()) {
                    Text("${order.amount} грн", color=Color(0xFFBDEEFF), fontSize=13.sp, fontWeight=FontWeight.Black)
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp), verticalAlignment=Alignment.CenterVertically) {
                if (order.isCod) PremiumStatusChip("НАЛОЖКА", Red)
                if (order.isPaid) PremiumStatusChip("ОПЛАЧЕНО", Green)
                if (order.myDelivery) PremiumStatusChip("МОЯ ОПЛАТА", Orange)
                if (!order.isCod && !order.isPaid && !order.myDelivery) {
                    Text("СТАТУС НЕ ВЫБРАН", color=Muted, fontSize=9.sp, letterSpacing=0.8.sp)
                }
            }
        }
    }
}

@Composable
private fun PremiumStatusChip(label: String, color: Color) {
    val shape = RoundedCornerShape(7.dp)
    Box(
        Modifier.shadow(4.dp, shape)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(color.copy(alpha=0.95f), color.copy(alpha=0.55f), Color(0xFF101722))
                ), shape
            )
            .border(0.8.dp, color.copy(alpha=0.9f), shape)
            .padding(horizontal=8.dp, vertical=5.dp)
    ) {
        Text(label, color=Color.White, fontSize=8.sp, fontWeight=FontWeight.Black, letterSpacing=0.4.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PremiumMicButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier.height(58.dp)
            .shadow(12.dp, shape)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color(0xFF8BE4FF), Color(0xFF168BC8), Color(0xFF063C67))
                ), shape
            )
            .border(1.4.dp, Color(0xFFC6F3FF), shape)
            .combinedClickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(Icons.Default.Mic, contentDescription = null, tint = Color.White, modifier = Modifier.size(23.dp))
            Text("ГОЛОСОВОЙ ВВОД", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Black, letterSpacing = 0.7.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GlossyActionButton(label: String, color: Color, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(modifier=modifier.heightIn(min=52.dp).shadow(6.dp, shape)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(color.copy(alpha=0.98f), color.copy(alpha=0.72f), color.copy(alpha=0.48f))), shape)
        .border(1.dp, Color.White.copy(alpha=0.38f), shape)
        .combinedClickable(enabled=enabled, onClick=onClick), contentAlignment=Alignment.Center) {
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Spacer(Modifier.fillMaxWidth(0.45f).height(2.dp).background(Color.White.copy(alpha=0.45f), RoundedCornerShape(50)))
            Text(label, modifier=Modifier.padding(horizontal=12.dp, vertical=9.dp), color=Color.White, fontWeight=FontWeight.Black, letterSpacing=0.6.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PaymentButtons(order: Order, compact: Boolean = false, onChange: (Order)->Unit) {
    if (compact) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            PaymentButton("Наложенный платёж", order.isCod, Red, Modifier.weight(1f), compact=true) {
                onChange(order.copy(isCod=!order.isCod, isPaid=if(!order.isCod) false else order.isPaid))
            }
            PaymentButton("Оплачено", order.isPaid, Green, Modifier.weight(1f), compact=true) {
                onChange(order.copy(isPaid=!order.isPaid, isCod=if(!order.isPaid) false else order.isCod))
            }
            PaymentButton("Моя оплата", order.myDelivery, Orange, Modifier.weight(1f), compact=true) {
                onChange(order.copy(myDelivery=!order.myDelivery))
            }
        }
        if (order.isCod && order.amount.isNotBlank()) Text("Наложенный платёж: ${order.amount} грн", color=Red, fontWeight=FontWeight.Bold, fontSize=12.sp)
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement=Arrangement.spacedBy(9.dp)) {
            PaymentButton("Наложенный платёж", order.isCod, Red, Modifier.fillMaxWidth()) {
                onChange(order.copy(isCod=!order.isCod, isPaid=if(!order.isCod) false else order.isPaid))
            }
            PaymentButton("Оплачено", order.isPaid, Green, Modifier.fillMaxWidth()) {
                onChange(order.copy(isPaid=!order.isPaid, isCod=if(!order.isPaid) false else order.isCod))
            }
            PaymentButton("Моя оплата", order.myDelivery, Orange, Modifier.fillMaxWidth()) {
                onChange(order.copy(myDelivery=!order.myDelivery))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun PaymentButton(label: String, active: Boolean, color: Color, modifier: Modifier, compact: Boolean = false, onClick:()->Unit) {
    val shape = RoundedCornerShape(14.dp)
    val face = if (active) color else PanelRaised
    val highlight = if (active) Color.White.copy(alpha=0.30f) else Color.White.copy(alpha=0.13f)
    Box(modifier=modifier.heightIn(min=if(compact) 38.dp else 52.dp).shadow(if(active) 7.dp else 4.dp, shape)
        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(face.copy(alpha=if(active) 0.98f else 1f), face.copy(alpha=0.72f), Panel)), shape)
        .border(BorderStroke(if(active) 1.6.dp else 1.dp, if(active) color else Color(0xFF64748B)), shape)
        .combinedClickable(onClick=onClick), contentAlignment=Alignment.Center) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) {
            if (!compact) Spacer(Modifier.fillMaxWidth(0.55f).height(2.dp).background(highlight, RoundedCornerShape(50)))
            Text(
                label,
                modifier=Modifier.fillMaxWidth().padding(horizontal=if(compact) 2.dp else 12.dp, vertical=if(compact) 4.dp else 9.dp),
                fontSize=if(compact) 9.sp else 14.sp,
                maxLines=1,
                softWrap=false,
                textAlign=androidx.compose.ui.text.style.TextAlign.Center,
                fontWeight=if(active) FontWeight.Bold else FontWeight.Medium,
                color=if(active) Color.White else Silver
            )
        }
    }
}

@Composable
private fun OrderEditor(initial: Order, knownOrders: List<Order>, isEditing: Boolean = false, onDismiss:()->Unit, onSave:(Order)->Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var order by remember { mutableStateOf(initial) }
    var voiceRaw by remember { mutableStateOf(initial.raw) }
    var speechLanguage by remember { mutableStateOf("ru-RU") }
    var guidedStep by remember { mutableIntStateOf(-1) }
    var awaitingProductVoice by remember { mutableStateOf(false) }
    var editingProductIndex by remember { mutableIntStateOf(-1) }
    var productDraft by remember { mutableStateOf("") }
    var startGuided by remember { mutableStateOf<((Int) -> Unit)?>(null) }
    var startProductVoice by remember { mutableStateOf<(() -> Unit)?>(null) }
    val tts = remember { TextToSpeech(context) { _ -> } }
    DisposableEffect(tts) { onDispose { tts.stop(); tts.shutdown() } }
    val voiceHandler = remember { Handler(Looper.getMainLooper()) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uri = photoUri
        if (success && uri != null) {
            runCyrillicOcr(context, uri) { recognized ->
                if (recognized.startsWith("__OCR_ERROR__:")) {
                    Toast.makeText(context, recognized.removePrefix("__OCR_ERROR__:").take(180), Toast.LENGTH_LONG).show()
                } else if (recognized.isNotBlank()) {
                    order = parseOcr(order, recognized)
                    Toast.makeText(context, "Текст распознан. Проверь заполненные поля.", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "Камера сделала фото, но OCR не нашёл текст. Попробуй снять накладную ровно, без бликов и ближе.", Toast.LENGTH_LONG).show()
                }
            }
        } else if (uri != null) {
            context.contentResolver.delete(uri, null, null)
        }
    }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
        if (!spoken.isNullOrBlank()) {
            if (awaitingProductVoice) {
                awaitingProductVoice = false
                order = order.copy(products = order.products + spoken.trim())
                Toast.makeText(context, "Позиция добавлена: ${spoken.trim()}", Toast.LENGTH_SHORT).show()
            } else if (guidedStep >= 0) {
                order = when (guidedStep) {
                    0 -> order.copy(city=capitalizePlace(spoken), region="")
                    1 -> order.copy(branch=spokenNumberToDigits(spoken))
                    2 -> { val parts = spoken.split(" ", limit=2); order.copy(surname=parts[0], firstName=parts.getOrNull(1).orEmpty(), middleName="") }
                    3 -> order.copy(phone=spoken.filter { it.isDigit() || it == '+' })
                    4 -> order.copy(amount=spoken.filter { it.isDigit() || it == ',' || it == '.' }.replace(',', '.'))
                    else -> order
                }
                val next = guidedStep + 1
                if (next < 5) startGuided?.invoke(next) else { guidedStep = -1; Toast.makeText(context, "Данные заполнены. Выбери оплату и добавь товары.", Toast.LENGTH_LONG).show() }
            } else {
                voiceRaw = listOf(voiceRaw, spoken).filter { it.isNotBlank() }.joinToString(". ")
                order = parseSpeech(order.copy(raw=voiceRaw), spoken)
            }
        } else if (awaitingProductVoice) {
            awaitingProductVoice = false
            Toast.makeText(context, "Не удалось распознать товар. Нажми + и повтори.", Toast.LENGTH_LONG).show()
        } else if (guidedStep >= 0) { guidedStep = -1; Toast.makeText(context, "Не удалось распознать ответ. Повтори диктовку.", Toast.LENGTH_LONG).show() }
    }
    startGuided = { step ->
        guidedStep = step
        val ru = listOf("Скажи город", "Скажи номер отделения Новой Почты", "Скажи фамилию и имя", "Скажи телефон", "Скажи сумму заказа в гривнах")
        val uk = listOf("Назви місто", "Назви номер відділення Нової пошти", "Назви прізвище та ім'я", "Назви телефон", "Назви суму замовлення у гривнях")
        val prompt = (if (speechLanguage == "ru-RU") ru else uk)[step]
        tts.language = Locale.forLanguageTag(speechLanguage)
        tts.speak(prompt, TextToSpeech.QUEUE_FLUSH, null, "order_step")
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLanguage)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        voiceHandler.postDelayed({ runCatching { speechLauncher.launch(intent) } }, 2600L)
    }
    startProductVoice = {
        awaitingProductVoice = true
        val prompt = if (speechLanguage == "ru-RU") "Какой товар?" else "Який товар?"
        tts.language = Locale.forLanguageTag(speechLanguage)
        tts.speak(prompt, TextToSpeech.QUEUE_FLUSH, null, "product_prompt")
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLanguage)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        voiceHandler.postDelayed({
            runCatching { speechLauncher.launch(intent) }.onFailure {
                awaitingProductVoice = false
                Toast.makeText(context, "Не удалось запустить диктовку товара.", Toast.LENGTH_LONG).show()
            }
        }, 1500L)
    }
    AlertDialog(
        containerColor = Panel,
        titleContentColor = Silver,
        textContentColor = Silver,
        onDismissRequest=onDismiss, title={Text(if(isEditing) "РЕДАКТИРОВАТЬ ЗАКАЗ" else "НОВЫЙ ЗАКАЗ", fontWeight=FontWeight.Black, letterSpacing=1.sp)},
        text={
            Column(Modifier.heightIn(max=590.dp).verticalScroll(rememberScrollState()), verticalArrangement=Arrangement.spacedBy(7.dp)) {
                OutlinedTextField(order.date,{order=order.copy(date=it)},label={Text("Дата отправки")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PremiumMicButton(modifier = Modifier.weight(1f)) { startGuided?.invoke(0) }
                    OutlinedButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Продиктуйте данные заказа")
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLanguage)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, speechLanguage)
                                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                            }
                            runCatching { speechLauncher.launch(intent) }
                                .onFailure { Toast.makeText(context, "Не удалось запустить распознавание речи.", Toast.LENGTH_LONG).show() }
                        },
                        modifier = Modifier.weight(1f).height(54.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text("ТЕКСТ", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
                val cityRegion = order.city + if (order.region.isNotBlank()) " (" + order.region + ")" else ""
                OutlinedTextField(cityRegion,{ value ->
                    val match = Regex("""^(.+?)\s*\((.+?)\)\s*$""").matchEntire(value.trim())
                    order = if (match != null) order.copy(city=match.groupValues[1].trim(), region=match.groupValues[2].trim())
                    else order.copy(city=capitalizePlace(value), region="")
                },label={Text("Город (область)")},placeholder={Text("Харьков (Харьковская область)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                OutlinedTextField(order.branch,{order=order.copy(branch=it)},label={Text("НП - отделение / номер накладной")},placeholder={Text("Например: 3 или 44595")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                val recipient = listOf(order.surname,order.firstName).filter{it.isNotBlank()}.joinToString(" ")
                OutlinedTextField(recipient,{ value ->
                    val parts=value.trim().split(Regex("""\s+"""),limit=2)
                    order=order.copy(surname=parts.firstOrNull().orEmpty(),firstName=parts.getOrNull(1).orEmpty(),middleName="")
                },label={Text("Фамилия и имя")},placeholder={Text("Иванов Сергей")},modifier=Modifier.fillMaxWidth(),singleLine=true)
                Field("Телефон",order.phone,KeyboardType.Phone){order=order.copy(phone=it)}
                val customerQuery = if (order.phone.filter { it.isDigit() }.length >= 3) order.phone.filter { it.isDigit() }.takeLast(10) else recipient.trim()
                val customerMatches = if (customerQuery.length >= 3) knownOrders.filter { customer ->
                    customer.id != initial.id && (
                        (order.phone.filter { it.isDigit() }.length >= 3 && customer.phone.filter { it.isDigit() }.contains(customerQuery)) ||
                        (recipient.trim().length >= 3 && (customer.surname + " " + customer.firstName).contains(customerQuery, true))
                    )
                }.distinctBy { it.phone.ifBlank { it.surname + it.firstName } }.take(3) else emptyList()
                if (customerMatches.isNotEmpty()) {
                    Text("ПОХОЖИЕ ПОСТОЯННЫЕ КЛИЕНТЫ", color=Muted, fontSize=11.sp, fontWeight=FontWeight.Bold)
                    customerMatches.forEach { customer ->
                        OutlinedButton(onClick={
                            order = order.copy(city=customer.city, region=customer.region, branch=customer.branch,
                                surname=customer.surname, firstName=customer.firstName, middleName=customer.middleName,
                                phone=customer.phone, deliveryCost=customer.deliveryCost)
                        }, modifier=Modifier.fillMaxWidth(), contentPadding=PaddingValues(horizontal=10.dp, vertical=7.dp)) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(listOf(customer.surname, customer.firstName).filter { it.isNotBlank() }.joinToString(" "), fontWeight=FontWeight.Bold)
                                Text(listOf(customer.phone, customer.city, customer.branch).filter { it.isNotBlank() }.joinToString(" • "), color=Muted, fontSize=11.sp)
                            }
                        }
                    }
                }
                Field("Сумма заказа, грн",order.amount,KeyboardType.Decimal){order=order.copy(amount=it)}
                Text("Статус оплаты:",fontSize=13.sp,color=Color.Gray)
                PaymentButtons(order) { order=it }
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
                    Text("СОСТАВ ЗАКАЗА", color=Muted, fontSize=12.sp, fontWeight=FontWeight.Bold)
                    OutlinedButton(
                        onClick={ startProductVoice?.invoke() },
                        modifier=Modifier.height(36.dp),
                        shape=RoundedCornerShape(8.dp),
                        border=BorderStroke(1.dp, Muted.copy(alpha=0.65f)),
                        colors=ButtonDefaults.outlinedButtonColors(contentColor=Silver),
                        contentPadding=PaddingValues(horizontal=10.dp, vertical=0.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription=null, modifier=Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Добавить товар", fontSize=13.sp, maxLines=1, softWrap=false)
                    }
                }
                order.products.forEachIndexed { index, product ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            "${index + 1}. $product",
                            modifier = Modifier.weight(1f),
                            color = Silver,
                            fontSize = 13.sp,
                            lineHeight = 17.sp
                        )
                        IconButton(
                            onClick = { productDraft = product; editingProductIndex = index },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription="Редактировать товар", tint=Muted, modifier=Modifier.size(17.dp))
                        }
                        IconButton(
                            onClick = { order = order.copy(products = order.products.filterIndexed { i, _ -> i != index }) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription="Удалить позицию", tint=Red, modifier=Modifier.size(18.dp))
                        }
                    }
                }
                if (awaitingProductVoice) Text("Слушаю название товара...", color=Green, fontSize=12.sp)
            }
        },
        confirmButton={Button(onClick={onSave(order)}){Text(if(isEditing) "Сохранить изменения" else "Сохранить заказ")}},
        dismissButton={TextButton(onClick=onDismiss){Text("Отмена")}}
    )
    if (editingProductIndex >= 0) {
        AlertDialog(
            containerColor = Panel,
            titleContentColor = Silver,
            textContentColor = Silver,
            onDismissRequest = { editingProductIndex = -1 },
            title = { Text("РЕДАКТИРОВАТЬ ТОВАР", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = productDraft,
                    onValueChange = { productDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Название товара") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val index = editingProductIndex
                    if (index in order.products.indices && productDraft.isNotBlank()) {
                        order = order.copy(products = order.products.toMutableList().also { it[index] = productDraft.trim() })
                    }
                    editingProductIndex = -1
                }) { Text("Сохранить") }
            },
            dismissButton = {
                TextButton(onClick = { editingProductIndex = -1 }) { Text("Отмена") }
            }
        )
    }
}

@Composable
private fun Field(label:String,value:String,type:KeyboardType=KeyboardType.Text,onValue:(String)->Unit) {
    OutlinedTextField(value,onValue,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true,
        keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=type))
}

private fun capitalizePlace(input: String): String {
    val cleaned = input.trim().replace(Regex("""\\s+"""), " ")
    if (cleaned.isBlank()) return cleaned
    return cleaned.lowercase(Locale.forLanguageTag("ru")).replaceFirstChar { ch ->
        if (ch.isLowerCase()) ch.titlecase(Locale.forLanguageTag("ru")) else ch.toString()
    }
}

private fun spokenNumberToDigits(input: String): String {
    val cleaned = input.lowercase(Locale.ROOT).replace(Regex("""[^\p{L}\d+]+"""), " ").trim()
    if (cleaned.isBlank()) return input.filter { it.isDigit() }.ifBlank { input }
    if (cleaned.all { it.isDigit() || it == ' ' || it == '+' }) return cleaned.filter { it.isDigit() }.ifBlank { input }
    val words = mapOf(
        "ноль" to 0, "нуль" to 0, "один" to 1, "одна" to 1, "одно" to 1, "одну" to 1,
        "два" to 2, "две" to 2, "три" to 3, "четыре" to 4, "чотири" to 4,
        "пять" to 5, "п'ять" to 5, "пʼять" to 5, "шесть" to 6, "шість" to 6,
        "семь" to 7, "сім" to 7, "восемь" to 8, "вісім" to 8, "девять" to 9, "дев'ять" to 9,
        "десять" to 10, "одиннадцать" to 11, "двенадцать" to 12, "тринадцать" to 13,
        "четырнадцать" to 14, "пятнадцать" to 15, "шестнадцать" to 16, "семнадцать" to 17,
        "восемнадцать" to 18, "девятнадцать" to 19, "двадцать" to 20, "двадцять" to 20,
        "тридцать" to 30, "сорок" to 40, "пятьдесят" to 50, "шестьдесят" to 60,
        "семьдесят" to 70, "восемьдесят" to 80, "девяносто" to 90
    )
    val ignored = setOf("отделение", "відділення", "номер", "нп", "новой", "почты", "нової", "пошти")
    val tokens = cleaned.split(Regex("""\s+""")).filter { it !in ignored }
    if (tokens.isEmpty()) return input.filter { it.isDigit() }.ifBlank { input }
    if (tokens.all { words[it] != null && words[it]!! < 10 }) return tokens.joinToString("") { words[it].toString() }
    val value = tokens.sumOf { words[it] ?: 0 }
    return if (value > 0) value.toString() else input.filter { it.isDigit() }.ifBlank { input }
}


private val ocrExecutor = Executors.newSingleThreadExecutor()

private fun runCyrillicOcr(
    context: android.content.Context,
    uri: Uri,
    onResult: (String) -> Unit
) {
    ocrExecutor.execute {
        var tess: TessBaseAPI? = null
        val result = runCatching {
            val dataRoot = File(context.filesDir, "tesseract")
            val tessdata = File(dataRoot, "tessdata")
            if (!tessdata.exists()) tessdata.mkdirs()
            listOf("rus.traineddata", "ukr.traineddata").forEach { name ->
                val target = File(tessdata, name)
                if (!target.exists() || target.length() < 100_000L) {
                    context.assets.open("tessdata/$name").use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                check(target.exists() && target.length() > 100_000L) { "OCR language file is missing: $name" }
            }

            val orientation = context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            val source = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it)
            } ?: throw IllegalStateException("Не удалось открыть фотографию")
            var bitmap = source
            val rotation = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            if (rotation != 0f) {
                val matrix = Matrix().apply { postRotate(rotation) }
                bitmap = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
                if (bitmap !== source) source.recycle()
            }

            // Bring small photos up to readable size and limit very large camera images.
            val longest = maxOf(bitmap.width, bitmap.height)
            val scale = when {
                longest < 1500 -> 1.5f
                longest > 2600 -> 2600f / longest
                else -> 1f
            }
            if (scale != 1f) {
                val scaled = Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== bitmap) bitmap.recycle()
                bitmap = scaled
            }

            // Grayscale image with a little contrast helps receipts and shipping labels.
            val processed = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
            Canvas(processed).drawBitmap(bitmap, 0f, 0f, paint)
            bitmap.recycle()

            tess = TessBaseAPI()
            check(tess?.init(dataRoot.absolutePath, "rus+ukr") == true) {
                "Не удалось загрузить русскую/украинскую OCR-модель"
            }
            tess?.setVariable("user_defined_dpi", "300")
            tess?.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            tess?.setImage(processed)
            val text = tess?.getUTF8Text().orEmpty()
            processed.recycle()
            text
        }.fold(
            onSuccess = { it },
            onFailure = { "__OCR_ERROR__: Ошибка OCR: ${it.message ?: it.javaClass.simpleName}" }
        )
        runCatching { tess?.recycle() }
        android.os.Handler(android.os.Looper.getMainLooper()).post { onResult(result) }
    }
}

private fun parseOcr(base: Order, text: String): Order {
    val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
    fun valueAfter(labels: List<String>, fallback: String): String {
        for (i in lines.indices) {
            val line = lines[i]
            val label = labels.firstOrNull { line.startsWith(it, ignoreCase = true) } ?: continue
            val value = line.substring(label.length).trim().trim(':', '-', ' ')
            if (value.isNotBlank()) return value
            if (i + 1 < lines.size) return lines[i + 1]
        }
        return fallback
    }
    val branchMatch = Regex("""(?i)(?:нова\s+пошта|новая\s+почта|н\s*п|відділен(?:ня|ні)|отделен(?:ие|ии))\s*(?:№|номер|#)?\s*[:\-]?\s*(\d{1,14})""").find(text)
    val phone = Regex("""(?:\+?38)?0\d[\d\s()\-]{8,}""").find(text)?.value?.replace(Regex("""[^\d+]"""), "") ?: base.phone
    val amount = Regex("""(\d+(?:[.,]\d{1,2})?)\s*(?:грив(?:ень|ны|на)?|грн|₴)""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.replace(",", ".") ?: base.amount
    val delivery = Regex("""(?:доставк[аи]|пересылк[аи])\s*[:\-]?\s*(\d+(?:[.,]\d{1,2})?)""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.replace(",", ".") ?: base.deliveryCost
    val city = capitalizePlace(valueAfter(listOf("Місто", "Город", "Населений пункт"), base.city))
    val region = valueAfter(listOf("Область", "Обл."), base.region)
    val surname = valueAfter(listOf("Прізвище", "Фамилия"), base.surname)
    val firstName = valueAfter(listOf("Ім'я", "Имя"), base.firstName)
    val branch = branchMatch?.groupValues?.get(1) ?: base.branch
    return base.copy(city=city, region=region, surname=surname, firstName=firstName,
        phone=phone, branch=branch, amount=amount, deliveryCost=delivery, raw=text)
}

private fun parseSpeech(base:Order, speech:String):Order {
    val t=speech.lowercase(Locale.ROOT)
    fun capture(pattern:String, fallback:String):String =
        Regex(pattern,RegexOption.IGNORE_CASE).find(speech)?.groupValues?.getOrNull(1)?.trim()?.trim(',', '.', ';') ?: fallback
    val phone=Regex("""(?:\+?38)?0\d[\d\s()\-]{8,}""").find(speech)?.value?.replace(Regex("""[^\d+]"""),"") ?: base.phone
    val branchPattern="""(?:нов(?:ая|ой)\s+почт(?:а|ы)|нова\s+пошта|н\s*п|відділен(?:ня|ні)|отделен(?:ие|ии))\s*(?:номер|№|#)?\s*(\d{1,14})"""
    val branch=Regex(branchPattern,RegexOption.IGNORE_CASE).find(speech)?.groupValues?.get(1) ?: base.branch
    val city=capture("""(?:город|місто)\s+([^,;.!]+)""",base.city)
    val region=capture("""(?:область|обл\.?)\s+([^,;.!]+)""",base.region)
    val recipient=capture("""(?:получатель|одержувач|фамилия\s+и\s+имя|прізвище\s+та\s+ім'я)\s+([^,;.!]+)""","")
    val surnameLabel=capture("""(?:фамилия|прізвище)\s+([\p{L}][\p{L}\-']*)""",base.surname)
    val firstLabel=capture("""(?:имя|ім'я)\s+([\p{L}][\p{L}\-']*)""",base.firstName)
    val recipientParts=recipient.trim().split(Regex("""\s+"""),limit=2)
    val surname=if(recipientParts.isNotEmpty() && recipient.isNotBlank()) recipientParts[0] else surnameLabel
    val firstName=if(recipientParts.size>1) recipientParts[1] else firstLabel
    val amount=Regex("""(?:сумма|сума|наложка|післяплата|наложенный\s+платеж)?\s*(\d+(?:[.,]\d{1,2})?)\s*(?:грив(?:ень|ны|на)?|грн|₴)""",RegexOption.IGNORE_CASE)
        .find(speech)?.groupValues?.get(1)?.replace(",",".") ?: base.amount
    val cod=t.contains("налож") || t.contains("післяплат")
    val paid=t.contains("оплачен") || t.contains("оплачено") || t.contains("предоплат")
    return base.copy(city=capitalizePlace(city),region=region,surname=surname,firstName=firstName,middleName="",
        phone=phone,branch=branch,amount=amount,
        isCod=if(cod)true else if(paid)false else base.isCod,
        isPaid=if(paid)true else if(cod)false else base.isPaid,raw=base.raw)
}
