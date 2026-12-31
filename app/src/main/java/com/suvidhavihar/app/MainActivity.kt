package com.suvidhavihar.app

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

// iOS System Palette
private val IosBg = Color(0xFFF2F2F7)
private val IosCard = Color(0xFFFFFFFF)
private val IosBlue = Color(0xFF007AFF)
private val IosGreen = Color(0xFF34C759)
private val IosOrange = Color(0xFFFF9500)
private val IosRed = Color(0xFFFF3B30)
private val IosIndigo = Color(0xFF5856D6)
private val IosTeal = Color(0xFF30B0C7)
private val IosTextPrimary = Color(0xFF1C1C1E)
private val IosTextSecondary = Color(0xFF8E8E93)
private val IosDivider = Color(0xFFE5E5EA)

data class ServiceItem(
    val title: String,
    val subtitle: String,
    val url: String,
    val icon: ImageVector,
    val tint: Color
)

data class SavedCa(
    val label: String,
    val caNumber: String,
    val type: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = IosBlue,
                    background = IosBg,
                    surface = IosCard
                )
            ) {
                SuvidhaViharApp()
            }
        }
    }
}

private fun loadSavedCas(context: Context): List<SavedCa> {
    val prefs = context.getSharedPreferences("suvidha_vihar_prefs", Context.MODE_PRIVATE)
    val raw = prefs.getString("saved_cas", "") ?: ""
    if (raw.isBlank()) return emptyList()
    return raw.split(";;").mapNotNull { entry ->
        val parts = entry.split("||")
        if (parts.size == 3) SavedCa(parts[0], parts[1], parts[2]) else null
    }
}

private fun persistSavedCas(context: Context, list: List<SavedCa>) {
    val prefs = context.getSharedPreferences("suvidha_vihar_prefs", Context.MODE_PRIVATE)
    val encoded = list.joinToString(";;") { "${it.label}||${it.caNumber}||${it.type}" }
    prefs.edit().putString("saved_cas", encoded).apply()
}

private fun copyToClipboard(context: Context, text: String, msg: String = "CA नंबर कॉपी हो गया") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("CA Number", text))
    Toast.makeText(context, "$msg: $text", Toast.LENGTH_SHORT).show()
}

@Composable
fun SuvidhaViharApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("suvidha_vihar_prefs", Context.MODE_PRIVATE) }

    var discomSelected by remember { mutableStateOf(prefs.getBoolean("sbpdcl_selected", false)) }
    var activeTab by remember { mutableIntStateOf(0) }
    var activeService by remember { mutableStateOf<ServiceItem?>(null) }
    var savedCas by remember { mutableStateOf(loadSavedCas(context)) }

    if (!discomSelected) {
        DiscomSelectionScreen(
            onSelectSbpdcl = {
                prefs.edit().putBoolean("sbpdcl_selected", true).apply()
                discomSelected = true
            }
        )
        return
    }

    if (activeService != null) {
        IosWebServiceScreen(
            service = activeService!!,
            savedCas = savedCas,
            onBack = { activeService = null }
        )
        return
    }

    Scaffold(
        containerColor = IosBg,
        bottomBar = {
            NavigationBar(
                containerColor = IosCard,
                tonalElevation = 0.dp
            ) {
                val tabs = listOf(
                    Triple("होम", Icons.Rounded.Home, 0),
                    Triple("सेवाएं", Icons.Rounded.GridView, 1),
                    Triple("मेरे CA", Icons.Rounded.CreditCard, 2),
                    Triple("1912 मदद", Icons.Rounded.SupportAgent, 3)
                )
                tabs.forEach { (label, icon, index) ->
                    NavigationBarItem(
                        selected = activeTab == index,
                        onClick = { activeTab = index },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = IosBlue,
                            selectedTextColor = IosBlue,
                            unselectedIconColor = IosTextSecondary,
                            unselectedTextColor = IosTextSecondary,
                            indicatorColor = IosBlue.copy(alpha = 0.12f)
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (activeTab) {
                0 -> HomeScreen(
                    savedCas = savedCas,
                    onOpenService = { activeService = it },
                    onGoToCaTab = { activeTab = 2 },
                    onSwitchDiscom = { discomSelected = false }
                )
                1 -> AllServicesScreen(onOpenService = { activeService = it })
                2 -> CaWalletScreen(
                    savedCas = savedCas,
                    onAddCa = { newItem ->
                        val updated = savedCas + newItem
                        savedCas = updated
                        persistSavedCas(context, updated)
                    },
                    onDeleteCa = { item ->
                        val updated = savedCas.filterNot { it == item }
                        savedCas = updated
                        persistSavedCas(context, updated)
                    },
                    onQuickPay = { ca ->
                        copyToClipboard(context, ca.caNumber, "CA कॉपी हुआ, अब पेस्ट करें")
                        activeService = ServiceItem(
                            "क्विक बिल पेमेंट",
                            "SBPDCL बिल व रिचार्ज",
                            "https://www.sbpdcl.co.in/frmQuickBillPaymentAll.aspx",
                            Icons.Rounded.Payment,
                            IosBlue
                        )
                    },
                    onSmartMeter = { ca ->
                        copyToClipboard(context, ca.caNumber, "CA कॉपी हुआ, अब पेस्ट करें")
                        activeService = ServiceItem(
                            "स्मार्ट मीटर पोर्टल",
                            "बैलेंस व रिचार्ज",
                            "https://biharbijlismartmeter.edfeesl.com/portal/",
                            Icons.Rounded.Speed,
                            IosGreen
                        )
                    }
                )
                3 -> HelpSupportScreen(onOpenService = { activeService = it })
            }
        }
    }
}

@Composable
fun DiscomSelectionScreen(onSelectSbpdcl: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IosBg)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(IosBlue),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Bolt,
                contentDescription = null,
                tint = Color(0xFFFFD60A),
                modifier = Modifier.size(50.dp)
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(
            "सुविधा विहार",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = IosTextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "अपनी बिजली कंपनी (DISCOM) चुनें",
            fontSize = 15.sp,
            color = IosTextSecondary
        )

        Spacer(Modifier.height(32.dp))

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = IosCard,
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectSbpdcl() }
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(IosBlue.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Bolt, null, tint = IosBlue, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "SBPDCL (साउथ बिहार)",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = IosTextPrimary
                    )
                    Text(
                        "South Bihar Power Distribution Co. Ltd.",
                        fontSize = 12.sp,
                        color = IosTextSecondary
                    )
                }
                Icon(Icons.Rounded.CheckCircle, null, tint = IosGreen)
            }
        }

        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onSelectSbpdcl,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = IosBlue),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("SBPDCL के साथ आगे बढ़ें", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun HomeScreen(
    savedCas: List<SavedCa>,
    onOpenService: (ServiceItem) -> Unit,
    onGoToCaTab: () -> Unit,
    onSwitchDiscom: () -> Unit
) {
    val context = LocalContext.current

    val quickCards = listOf(
        ServiceItem(
            "क्विक बिल पेमेंट",
            "बिल देखें, PDF व पेमेंट",
            "https://www.sbpdcl.co.in/frmQuickBillPaymentAll.aspx",
            Icons.Rounded.Payment,
            IosBlue
        ),
        ServiceItem(
            "स्मार्ट मीटर",
            "बैलेंस, खपत व रिचार्ज",
            "https://biharbijlismartmeter.edfeesl.com/portal/",
            Icons.Rounded.Speed,
            IosGreen
        ),
        ServiceItem(
            "कंज्यूमर लॉगिन",
            "12 माह बिल व रसीद",
            "https://www.sbpdcl.co.in/frmLoginBG.aspx",
            Icons.Rounded.Person,
            IosIndigo
        ),
        ServiceItem(
            "शिकायत (CCRS)",
            "गलत बिल / नो पावर",
            "https://ccrs.bsphcl.co.in/",
            Icons.Rounded.ReportProblem,
            IosRed
        )
    )

    val popularList = listOf(
        ServiceItem(
            "नया बिजली कनेक्शन",
            "ऑनलाइन आवेदन व गाइडलाइंस",
            "https://www.sbpdcl.co.in/frmNewConnectionInst.aspx",
            Icons.Rounded.AddCircle,
            IosGreen
        ),
        ServiceItem(
            "लोड / नाम / कैटेगरी बदलाव",
            "सुविधा कंज्यूमर एक्टिविटीज व सुधार",
            "https://www.sbpdcl.co.in/",
            Icons.Rounded.Build,
            IosOrange
        ),
        ServiceItem(
            "पावर आउटेज शेड्यूल",
            "अपने क्षेत्र में बिजली कटौती की जानकारी",
            "https://www.sbpdcl.co.in/frmDisplayPowerOutageO.aspx",
            Icons.Rounded.PowerOff,
            IosRed
        ),
        ServiceItem(
            "125 यूनिट सब्सिडी व सोलर",
            "सब्सिडी परित्याग और PM सूर्य घर",
            "https://www.sbpdcl.co.in/",
            Icons.Rounded.WbSunny,
            IosOrange
        )
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "सुविधा विहार",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = IosTextPrimary
                    )
                    Text(
                        "SBPDCL • साउथ बिहार बिजली सेवा",
                        fontSize = 13.sp,
                        color = IosTextSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = IosGreen.copy(alpha = 0.14f),
                    modifier = Modifier.clickable { onSwitchDiscom() }
                ) {
                    Text(
                        "SBPDCL ✓",
                        color = Color(0xFF1B8A3A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Saved CA Quick Card
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = IosCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (savedCas.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onGoToCaTab() }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(IosBlue.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = IosBlue)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "अपना CA नंबर सेव करें",
                                fontWeight = FontWeight.SemiBold,
                                color = IosTextPrimary,
                                fontSize = 15.sp
                            )
                            Text(
                                "एक टैप में कॉपी करके तुरंत बिल भरें",
                                color = IosTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = IosTextSecondary)
                    }
                } else {
                    val primary = savedCas.first()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${primary.label} (${primary.type})",
                                fontSize = 12.sp,
                                color = IosTextSecondary
                            )
                            Text(
                                "CA: ${primary.caNumber}",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = IosTextPrimary
                            )
                        }
                        FilledTonalButton(
                            onClick = { copyToClipboard(context, primary.caNumber) },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("कॉपी", fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        // 2x2 Quick Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    QuickTile(quickCards[0], Modifier.weight(1f), onOpenService)
                    QuickTile(quickCards[1], Modifier.weight(1f), onOpenService)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    QuickTile(quickCards[2], Modifier.weight(1f), onOpenService)
                    QuickTile(quickCards[3], Modifier.weight(1f), onOpenService)
                }
            }
        }

        // Grouped iOS List
        item {
            Text(
                "जरूरी सेवाएं",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = IosTextSecondary,
                modifier = Modifier.padding(start = 6.dp)
            )
            Spacer(Modifier.height(8.dp))
            IosServiceGroup(items = popularList, onOpenService = onOpenService)
        }
    }
}

@Composable
fun QuickTile(
    service: ServiceItem,
    modifier: Modifier,
    onOpenService: (ServiceItem) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = IosCard,
        modifier = modifier.clickable { onOpenService(service) }
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(service.tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(service.icon, null, tint = service.tint, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(
                service.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = IosTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                service.subtitle,
                fontSize = 12.sp,
                color = IosTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun IosServiceGroup(
    items: List<ServiceItem>,
    onOpenService: (ServiceItem) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = IosCard,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            items.forEachIndexed { idx, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenService(item) }
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(item.tint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(item.icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            item.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = IosTextPrimary
                        )
                        Text(
                            item.subtitle,
                            fontSize = 12.sp,
                            color = IosTextSecondary
                        )
                    }
                    Icon(Icons.Rounded.KeyboardArrowRight, null, tint = IosTextSecondary)
                }
                if (idx < items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 60.dp),
                        color = IosDivider,
                        thickness = 0.6.dp
                    )
                }
            }
        }
    }
}

@Composable
fun AllServicesScreen(onOpenService: (ServiceItem) -> Unit) {
    val billingServices = listOf(
        ServiceItem("क्विक बिल पेमेंट व व्यू बिल", "पोस्टपेड व स्मार्ट पोस्टपेड पेमेंट / PDF", "https://www.sbpdcl.co.in/frmQuickBillPaymentAll.aspx", Icons.Rounded.Payment, IosBlue),
        ServiceItem("स्मार्ट मीटर प्रीपेड पोर्टल", "बैलेंस, डेली डिडक्शन और रिचार्ज", "https://biharbijlismartmeter.edfeesl.com/portal/", Icons.Rounded.Speed, IosGreen),
        ServiceItem("कंज्यूमर लॉगिन (12 माह हिस्ट्री)", "पुराने बिल, पेमेंट रसीद व खपत ग्राफ", "https://www.sbpdcl.co.in/frmLoginBG.aspx", Icons.Rounded.ReceiptLong, IosIndigo),
        ServiceItem("नया कंज्यूमर रजिस्ट्रेशन", "CA नंबर व मोबाइल नंबर लिंक करें", "https://www.sbpdcl.co.in/frmConsumerReg.aspx", Icons.Rounded.PersonAdd, IosTeal),
        ServiceItem("125 यूनिट मुफ्त बिजली सब्सिडी", "सब्सिडी परित्याग और जानकारी", "https://www.sbpdcl.co.in/", Icons.Rounded.VolunteerActivism, IosOrange)
    )

    val connectionServices = listOf(
        ServiceItem("नया बिजली कनेक्शन गाइड", "दस्तावेज़ व ऑनलाइन आवेदन प्रक्रिया", "https://www.sbpdcl.co.in/frmNewConnectionInst.aspx", Icons.Rounded.AddCircle, IosGreen),
        ServiceItem("हर घर बिजली पोर्टल", "कनेक्शन आवेदन, लॉगिन व स्टेटस", "https://hargharbijli.bsphcl.co.in/", Icons.Rounded.Bolt, IosBlue),
        ServiceItem("लोड / नाम / कैटेगरी / डिस्कनेक्शन", "सुविधा कंज्यूमर एक्टिविटीज व बिल सुधार", "https://www.sbpdcl.co.in/", Icons.Rounded.Build, IosOrange),
        ServiceItem("रूफटॉप सोलर (PM सूर्य घर)", "सोलर पैनल व नेट मीटरिंग आवेदन", "https://www.sbpdcl.co.in/", Icons.Rounded.WbSunny, Color(0xFFFFB300))
    )

    val utilityTools = listOf(
        ServiceItem("शेड्यूल्ड पावर आउटेज", "बिजली कटौती का समय व विवरण", "https://www.sbpdcl.co.in/frmDisplayPowerOutageO.aspx", Icons.Rounded.PowerOff, IosRed),
        ServiceItem("लोड कैलकुलेटर", "घर के उपकरणों का कुल लोड (W/kW)", "https://www.sbpdcl.co.in/frmLoadCalculatorO.aspx", Icons.Rounded.Calculate, IosIndigo),
        ServiceItem("खपत (Consumption) कैलकुलेटर", "प्रतिदिन व मासिक यूनिट का अनुमान", "https://www.sbpdcl.co.in/frmConsumptionCalculatorO.aspx", Icons.Rounded.Calculate, IosTeal)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Text("सभी SBPDCL सेवाएं", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = IosTextPrimary)
        }
        item {
            SectionTitle("बिल, रिचार्ज और खाता")
            IosServiceGroup(billingServices, onOpenService)
        }
        item {
            SectionTitle("कनेक्शन और सर्विस रिक्वेस्ट")
            IosServiceGroup(connectionServices, onOpenService)
        }
        item {
            SectionTitle("पावर आउटेज और कैलकुलेटर")
            IosServiceGroup(utilityTools, onOpenService)
        }
    }
}

@Composable
fun SectionTitle(title: String) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = IosTextSecondary,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

@Composable
fun CaWalletScreen(
    savedCas: List<SavedCa>,
    onAddCa: (SavedCa) -> Unit,
    onDeleteCa: (SavedCa) -> Unit,
    onQuickPay: (SavedCa) -> Unit,
    onSmartMeter: (SavedCa) -> Unit
) {
    val context = LocalContext.current
    var showDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("मेरे CA नंबर", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = IosTextPrimary)
            Button(
                onClick = { showDialog = true },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = IosBlue)
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("जोड़ें")
            }
        }

        Spacer(Modifier.height(16.dp))

        if (savedCas.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = IosCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.CreditCard, null, tint = IosTextSecondary, modifier = Modifier.size(44.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("कोई CA नंबर सेव नहीं है", fontWeight = FontWeight.SemiBold, color = IosTextPrimary)
                    Text(
                        "अपना या घर का CA नंबर सेव करें ताकि बार-बार टाइप न करना पड़े।",
                        fontSize = 13.sp,
                        color = IosTextSecondary
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(savedCas) { ca ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = IosCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ca.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = IosTextPrimary)
                                    Text("CA: ${ca.caNumber} • ${ca.type}", fontSize = 13.sp, color = IosTextSecondary)
                                }
                                IconButton(onClick = { copyToClipboard(context, ca.caNumber) }) {
                                    Icon(Icons.Rounded.ContentCopy, "Copy", tint = IosBlue)
                                }
                                IconButton(onClick = { onDeleteCa(ca) }) {
                                    Icon(Icons.Rounded.Delete, "Delete", tint = IosRed)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { onQuickPay(ca) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("बिल पेमेंट", fontSize = 13.sp)
                                }
                                Button(
                                    onClick = { onSmartMeter(ca) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = IosGreen),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("स्मार्ट मीटर", fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        var label by remember { mutableStateOf("") }
        var caNum by remember { mutableStateOf("") }
        var isPrepaid by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("नया CA नंबर सेव करें") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("नाम (जैसे: घर, दुकान)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = caNum,
                        onValueChange = { caNum = it.filter { ch -> ch.isDigit() } },
                        label = { Text("CA नंबर (कंज्यूमर नंबर)") },
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isPrepaid,
                            onClick = { isPrepaid = true },
                            label = { Text("स्मार्ट प्रीपेड") }
                        )
                        FilterChip(
                            selected = !isPrepaid,
                            onClick = { isPrepaid = false },
                            label = { Text("पोस्टपेड") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (caNum.isNotBlank()) {
                        onAddCa(
                            SavedCa(
                                label = label.ifBlank { "मेरा कनेक्शन" },
                                caNumber = caNum.trim(),
                                type = if (isPrepaid) "स्मार्ट प्रीपेड" else "पोस्टपेड"
                            )
                        )
                        showDialog = false
                    }
                }) {
                    Text("सेव करें")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDialog = false }) { Text("रद्द करें") }
            }
        )
    }
}

@Composable
fun HelpSupportScreen(onOpenService: (ServiceItem) -> Unit) {
    val context = LocalContext.current

    fun dial(number: String) {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
    }

    fun sendSms(body: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:5667700"))
        intent.putExtra("sms_body", body)
        context.startActivity(intent)
    }

    fun openWhatsApp() {
        val uri = Uri.parse("https://wa.me/919031683592")
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }

    val onlineComplaints = listOf(
        ServiceItem("ऑनलाइन शिकायत (CCRS पोर्टल)", "शिकायत दर्ज करें व स्टेटस ट्रैक करें", "https://ccrs.bsphcl.co.in/", Icons.Rounded.ReportProblem, IosRed),
        ServiceItem("SBPDCL शिकायत फॉर्म व विवरण", "फ्यूज कॉल सेंटर व अन्य माध्यम", "https://www.sbpdcl.co.in/ComplaintFormLatest.aspx", Icons.Rounded.SupportAgent, IosBlue)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("शिकायत और 1912 मदद", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = IosTextPrimary)
        }

        item {
            SectionTitle("ऑनलाइन शिकायत पोर्टल")
            IosServiceGroup(onlineComplaints, onOpenService)
        }

        item {
            SectionTitle("सीधा कॉल और व्हाट्सऐप")
            Surface(shape = RoundedCornerShape(16.dp), color = IosCard) {
                Column {
                    ActionRow("1912 टोल-फ्री हेल्पलाइन", "24x7 बिजली शिकायत के लिए कॉल करें", Icons.Rounded.Phone, IosGreen) { dial("1912") }
                    HorizontalDivider(modifier = Modifier.padding(start = 60.dp), color = IosDivider, thickness = 0.6.dp)
                    ActionRow("1800-202-2813 कस्टमर केयर", "SBPDCL टोल-फ्री सपोर्ट नंबर", Icons.Rounded.Phone, IosBlue) { dial("18002022813") }
                    HorizontalDivider(modifier = Modifier.padding(start = 60.dp), color = IosDivider, thickness = 0.6.dp)
                    ActionRow("WhatsApp चैटबॉट (+91-9031683592)", "व्हाट्सऐप पर सीधे शिकायत दर्ज करें", Icons.Rounded.Chat, Color(0xFF25D366)) { openWhatsApp() }
                    HorizontalDivider(modifier = Modifier.padding(start = 60.dp), color = IosDivider, thickness = 0.6.dp)
                    ActionRow("मिस्ड कॉल शिकायत (+91-9953101311)", "रजिस्टर्ड नंबर से मिस्ड कॉल दें", Icons.Rounded.PhoneMissed, IosOrange) { dial("+919953101311") }
                    HorizontalDivider(modifier = Modifier.padding(start = 60.dp), color = IosDivider, thickness = 0.6.dp)
                    ActionRow("विजिलेंस हेल्पलाइन (9264454457)", "भ्रष्टाचार या अनियमितता की शिकायत", Icons.Rounded.Security, IosRed) { dial("9264454457") }
                }
            }
        }

        item {
            SectionTitle("SMS शिकायत (5667700 पर)")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = { sendSms("No Power") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("No Power", fontSize = 12.sp)
                }
                FilledTonalButton(onClick = { sendSms("MTR") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("मीटर (MTR)", fontSize = 12.sp)
                }
                FilledTonalButton(onClick = { sendSms("SOS") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) {
                    Text("आपात (SOS)", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun ActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tint),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = IosTextPrimary)
            Text(subtitle, fontSize = 12.sp, color = IosTextSecondary)
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = IosTextSecondary)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun IosWebServiceScreen(
    service: ServiceItem,
    savedCas: List<SavedCa>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var progress by remember { mutableFloatStateOf(0f) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        filePathCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        filePathCallback = null
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onBack()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IosBg)
    ) {
        // iOS Navigation Header
        Surface(color = IosCard, shadowElevation = 1.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onBack() }
                            .padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.KeyboardArrowLeft, "वापस", tint = IosBlue)
                        Text("वापस", color = IosBlue, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }

                    Text(
                        text = service.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = IosTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                    )

                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Rounded.Refresh, "रीलोड", tint = IosBlue)
                    }
                }

                // Saved CA Quick Copy Strip
                if (savedCas.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(IosBg)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("CA कॉपी:", fontSize = 12.sp, color = IosTextSecondary)
                        savedCas.forEach { ca ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = IosCard,
                                modifier = Modifier.clickable {
                                    copyToClipboard(context, ca.caNumber, "${ca.label} CA कॉपी हुआ")
                                }
                            ) {
                                Text(
                                    "${ca.label}: ${ca.caNumber}",
                                    fontSize = 12.sp,
                                    color = IosBlue,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }

                if (progress > 0f && progress < 1f) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp),
                        color = IosBlue,
                        trackColor = Color.Transparent
                    )
                }
            }
        }

        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    webViewRef = this
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress / 100f
                        }

                        override fun onShowFileChooser(
                            webView: WebView?,
                            callback: ValueCallback<Array<Uri>>?,
                            fileChooserParams: FileChooserParams?
                        ): Boolean {
                            filePathCallback?.onReceiveValue(null)
                            filePathCallback = callback
                            filePicker.launch("*/*")
                            return true
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val url = request?.url?.toString() ?: return false
                            if (url.startsWith("http://") || url.startsWith("https://")) {
                                return false
                            }
                            return try {
                                val intent = if (url.startsWith("intent://")) {
                                    Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                                } else {
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                }
                                ctx.startActivity(intent)
                                true
                            } catch (e: Exception) {
                                Toast.makeText(ctx, "इस लिंक को खोलने वाला ऐप फोन में नहीं मिला", Toast.LENGTH_SHORT).show()
                                true
                            }
                        }
                    }

                    setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                        try {
                            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                            val req = DownloadManager.Request(Uri.parse(url)).apply {
                                setTitle(fileName)
                                setDescription("सुविधा विहार से डाउनलोड हो रहा है...")
                                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                            }
                            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                            dm.enqueue(req)
                            Toast.makeText(ctx, "डाउनलोड शुरू हो गया: $fileName", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    }

                    loadUrl(service.url)
                }
            }
        )
    }
}
