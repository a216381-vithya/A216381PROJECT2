package com.example.a216381_cikguizwan_project2

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.Email // Required for Profile Screen
import androidx.compose.material.icons.filled.Person // Required for Profile Screen
import androidx.compose.material.icons.filled.Phone // Required for Profile Screen
import androidx.compose.material3.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur // Required for Glassmorphic Blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector // Required for Profile Screen Custom Items
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle // Required for Italic Subtitle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import coil.compose.AsyncImage
import com.google.firebase.firestore.FirebaseFirestore
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ApiFoodItem(
    val barcode: String,
    val productName: String,
    val expiryDurationDays: Int,
    val standardCategory: String
)

data class BookingRecord(
    val id: String,
    val restaurantName: String,
    val restaurantImage: String,
    val customerName: String,
    val bookingDate: String
)

data class DeliveryRecord(
    val id: String,
    val foodName: String,
    val restaurantName: String,
    val customerName: String,
    val address: String,
    val price: String
)

data class MenuItem(val name: String, val price: String, val image: String)

data class Restaurant(
    val name: String, val rating: String, val distance: String, val location: String,
    val imageUrl: String, val category: String, val description: String, val menuItems: List<MenuItem>
)

data class BookingUiState(
    val customerName: String = "",
    val bookingDate: String = "",
    val selectedRestaurant: String = "",
    val restaurantImage: String = "",
    val lastActionSummary: String = "",
    val lastActionPrice: String = "",
    val confirmedBookings: List<BookingRecord> = emptyList(),
    val confirmedOrders: List<DeliveryRecord> = emptyList(),
    val userBio: String = "SDG 2: Zero Hunger Supporter",
    val userEmail: String = "",
    val userPhone: String = "",
    val scannedBarcode: String = "",
    val fetchedApiProduct: ApiFoodItem? = null,
    val isFetchingApi: Boolean = false,
    val cloudDonatedItems: List<Map<String, String>> = emptyList(),
    val localRoomMockFridgeItems: List<Map<String, String>> = emptyList()
)

// ==========================================
// NATIVE SQLITE PERSISTENCE HELPER
// ==========================================
class NomNomSqliteHelper(context: Context) : SQLiteOpenHelper(context, "NomNomNative.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE booking_table (id TEXT PRIMARY KEY, restaurantName TEXT, restaurantImage TEXT, customerName TEXT, bookingDate TEXT)")
        db.execSQL("CREATE TABLE delivery_table (id TEXT PRIMARY KEY, foodName TEXT, restaurantName TEXT, customerName TEXT, address TEXT, price TEXT)")
        db.execSQL("CREATE TABLE local_fridge_table (id TEXT PRIMARY KEY, barcode TEXT, name TEXT, expiry TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE TABLE IF NOT EXISTS local_fridge_table (id TEXT PRIMARY KEY, barcode TEXT, name TEXT, expiry TEXT)")
        }
    }

    fun insertBooking(booking: BookingRecord) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", booking.id)
            put("restaurantName", booking.restaurantName)
            put("restaurantImage", booking.restaurantImage)
            put("customerName", booking.customerName)
            put("bookingDate", booking.bookingDate)
        }
        db.insert("booking_table", null, values)
    }

    fun getAllBookings(): List<BookingRecord> {
        val list = mutableListOf<BookingRecord>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM booking_table", null)
        if (cursor.moveToFirst()) {
            do {
                list.add(BookingRecord(
                    cursor.getString(0), cursor.getString(1), cursor.getString(2),
                    cursor.getString(3), cursor.getString(4)
                ))
            } while (cursor.moveToNext())
        }
        cursor.close()
        return list
    }

    fun deleteBooking(id: String) {
        writableDatabase.delete("booking_table", "id = ?", arrayOf(id))
    }

    fun insertOrder(order: DeliveryRecord) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", order.id)
            put("foodName", order.foodName)
            put("restaurantName", order.restaurantName)
            put("customerName", order.customerName)
            put("address", order.address)
            put("price", order.price)
        }
        db.insert("delivery_table", null, values)
    }

    fun getAllOrders(): List<DeliveryRecord> {
        val list = mutableListOf<DeliveryRecord>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM delivery_table", null)
        if (cursor.moveToFirst()) {
            do {
                list.add(DeliveryRecord(
                    cursor.getString(0), cursor.getString(1), cursor.getString(2),
                    cursor.getString(3), cursor.getString(4), cursor.getString(5)
                ))
            } while (cursor.moveToNext())
        }
        cursor.close()
        return list
    }

    fun deleteOrder(id: String) {
        writableDatabase.delete("delivery_table", "id = ?", arrayOf(id))
    }

    fun saveToLocalFridge(id: String, barcode: String, name: String, expiry: String) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", id)
            put("barcode", barcode)
            put("name", name)
            put("expiry", expiry)
        }
        db.insert("local_fridge_table", null, values)
    }

    fun getLocalFridgeItems(): List<Map<String, String>> {
        val list = mutableListOf<Map<String, String>>()
        val db = readableDatabase
        val cursor = db.rawQuery("SELECT * FROM local_fridge_table", null)
        if (cursor.moveToFirst()) {
            do {
                list.add(mapOf(
                    "id" to cursor.getString(0),
                    "barcode" to cursor.getString(1),
                    "name" to cursor.getString(2),
                    "expiry" to cursor.getString(3)
                ))
            } while (cursor.moveToNext())
        }
        cursor.close()
        return list
    }
}


class BookingViewModel(private val dbHelper: NomNomSqliteHelper) : ViewModel() {
    var uiState by mutableStateOf(BookingUiState())
        private set

    init {
        refreshData()
    }

    fun refreshData() {
        uiState = uiState.copy(
            confirmedBookings = dbHelper.getAllBookings(),
            confirmedOrders = dbHelper.getAllOrders(),
            localRoomMockFridgeItems = dbHelper.getLocalFridgeItems()
        )

        FirebaseFirestore.getInstance()
            .collection("donations")
            .get()
            .addOnSuccessListener { snapshot ->
                val items = snapshot.documents.map { doc ->
                    mapOf(
                        "id" to (doc.getString("id") ?: ""),
                        "productName" to (doc.getString("productName") ?: ""),
                        "barcode" to (doc.getString("barcode") ?: ""),
                        "timestamp" to (doc.getString("timestamp") ?: "Just Now"),
                        "status" to (doc.getString("status") ?: "Available")
                    )
                }
                uiState = uiState.copy(cloudDonatedItems = items)
            }
    }

    fun updateName(n: String) { uiState = uiState.copy(customerName = n) }
    fun updateDate(d: String) { uiState = uiState.copy(bookingDate = d) }
    fun updateBio(b: String) { uiState = uiState.copy(userBio = b) }
    fun updateEmail(e: String) { uiState = uiState.copy(userEmail = e) }
    fun updatePhone(p: String) { uiState = uiState.copy(userPhone = p) }
    fun setBookingDetails(n: String, img: String) { uiState = uiState.copy(selectedRestaurant = n, restaurantImage = img) }

    fun confirmTableBooking() {
        val new = BookingRecord(System.currentTimeMillis().toString(), uiState.selectedRestaurant, uiState.restaurantImage, uiState.customerName, uiState.bookingDate)
        dbHelper.insertBooking(new)
        uiState = uiState.copy(
            lastActionSummary = "Reserved for ${uiState.customerName} on ${uiState.bookingDate}",
            lastActionPrice = "Booking Confirmed"
        )
        refreshData()
    }

    fun confirmFoodOrder(food: String, res: String, custName: String, addr: String, price: String) {
        val new = DeliveryRecord(System.currentTimeMillis().toString(), food, res, custName, addr, price)
        dbHelper.insertOrder(new)
        uiState = uiState.copy(
            selectedRestaurant = res,
            lastActionSummary = "Ordered: $food\nReceiver: $custName\nDeliver to: $addr",
            lastActionPrice = price
        )
        refreshData()
    }

    fun removeOrder(orderId: String) {
        dbHelper.deleteOrder(orderId)
        refreshData()
    }

    fun removeBooking(bookingId: String) {
        dbHelper.deleteBooking(bookingId)
        refreshData()
    }

    fun processCameraSensorCapture(scannedCode: String) {
        uiState = uiState.copy(scannedBarcode = scannedCode, isFetchingApi = true)
        CoroutineScope(Dispatchers.IO).launch {
            val productResult = when(scannedCode) {
                "955123456789" -> ApiFoodItem(scannedCode, "Organic Surplus Rice Pack", 14, "Grains")
                "955987654321" -> ApiFoodItem(scannedCode, "Fresh Community Vegetables Blend", 5, "Produce")
                else -> ApiFoodItem(scannedCode, "Scanned Food Item (#${scannedCode.takeLast(4)})", 7, "Snacks & Groceries")
            }
            withContext(Dispatchers.Main) {
                uiState = uiState.copy(fetchedApiProduct = productResult, isFetchingApi = false)
            }
        }
    }

    fun saveProductToLocalPersistenceRoom() {
        val product = uiState.fetchedApiProduct ?: return
        val uniqueId = System.currentTimeMillis().toString()
        dbHelper.saveToLocalFridge(
            id = uniqueId,
            barcode = product.barcode,
            name = product.productName,
            expiry = "${product.expiryDurationDays} Days Left"
        )
        refreshData()
    }

    fun pushDonationToFirebaseCloud(itemName: String, barcode: String) {
        val cloudPayload = mapOf(
            "id" to System.currentTimeMillis().toString(),
            "productName" to itemName,
            "barcode" to barcode,
            "timestamp" to "Just Now",
            "status" to "Available at Community Food Bank"
        )

        FirebaseFirestore.getInstance()
            .collection("donations")
            .document(cloudPayload["id"]!!)
            .set(cloudPayload)
            .addOnSuccessListener {
                refreshData()
            }
    }
}

class BookingViewModelFactory(private val dbHelper: NomNomSqliteHelper) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BookingViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return BookingViewModel(dbHelper) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}


val restaurantList = listOf(
    Restaurant("BBQ House 🔥", "4.5", "1 km", "Kuala Lumpur", "https://images.unsplash.com/photo-1555939594-58d7cb561ad1?w=800", "Western", "Premium smoked meats and authentic BBQ flavors.",
        listOf(
            MenuItem("Signature Beef Ribs", "RM 45.00", "https://images.unsplash.com/photo-1544025162-d76694265947?w=400"),
            MenuItem("Grilled Chicken Wings", "RM 18.00", "https://images.unsplash.com/photo-1527477396000-e27163b481c2?w=400"),
            MenuItem("Lamb Chop", "RM 38.00", "https://www.internationalcuisine.com/wp-content/uploads/2017/07/New-Zealand-Lamb.-chops-1-684x1024.jpg"),
            MenuItem("Coleslaw Salad", "RM 6.00", "https://images.unsplash.com/photo-1550304943-4f24f54ddde9?w=400")
        )
    ),
    Restaurant("Sushi King 🍣", "4.2", "2 km", "Subang", "https://images.stockcake.com/public/a/5/8/a58f1cfe-fe92-4c01-8618-99c0f479a7f0_large/delicious-sushi-platter-stockcake.jpg", "Japanese", "Freshly sliced sashimi and hand-rolled maki.",
        listOf(
            MenuItem("Salmon Sashimi", "RM 32.00", "https://images.unsplash.com/photo-1583623025817-d180a2221d0a?w=400"),
            MenuItem("Tempura Prawn", "RM 22.00", "https://images.unsplash.com/photo-1599487488170-d11ec9c172f0?w=400"),
            MenuItem("Chicken Katsu Don", "RM 19.50", "https://www.marionskitchen.com/wp-content/uploads/2023/03/Katsudon-05.jpg"),
            MenuItem("Miso Soup", "RM 5.00", "https://cdn.foodaciously.com/static/recipes/4d87a644-f898-4736-86ec-f9f039503245/vegan-daikon-miso-soup-recipe-c952aaa4df61c8a62d5727501bd774dc-1280.webp")
        )
    ),
    Restaurant("Pizza Hut 🍕", "4.6", "1.5 km", "Bangi", "https://images.unsplash.com/photo-1513104890138-7c749659a591?w=800", "Western", "World-famous pizzas and pasta combos.",
        listOf(
            MenuItem("Hawaiian Chicken", "RM 25.00", "https://images.unsplash.com/photo-1565299624946-b28f40a0ae38?w=400"),
            MenuItem("Garlic Bread", "RM 8.50", "https://cookingwithmammac.com/wp-content/uploads/2024/02/Italian-Garlic-Bread-Pic.jpg"),
            MenuItem("Pepperoni Feast", "RM 32.00", "https://images.unsplash.com/photo-1604382354936-07c5d9983bd3?w=400"),
            MenuItem("Mushroom Soup", "RM 12.00", "https://images.unsplash.com/photo-1547592166-23ac45744acd?w=400")
        )
    ),
    Restaurant("Nasi Lemak Corner 🍛", "4.8", "0.5 km", "Bangi", "https://foreignfork.com/wp-content/uploads/2025/10/Feature-Image-Nasi-Lemak-25.jpg", "Malay", "Authentic Malaysian flavors with spicy sambal and fragrant coconut rice.",
        listOf(
            MenuItem("Nasi Lemak Ayam", "RM 12.50", "https://www.malaymail.com/uploads/imported_images/2018/2018-10/nasi_lemak_ayam_goreng_041018_1.jpg"),
            MenuItem("Rendang Daging", "RM 15.00", "https://images.unsplash.com/photo-1589302168068-964664d93dc0?w=400"),
            MenuItem("Sambal Sotong", "RM 8.00", "https://cdn.motherhood.com.my/wp-content/uploads/sites/2/2021/09/22111340/motherhoodcommy-5.jpg"),
            MenuItem("Teh Tarik Kaw", "RM 3.50", "https://media-cdn.tripadvisor.com/media/photo-s/15/1f/a6/79/teh-tarik-a-hot-milk.jpg")
        )
    )
)


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val context = LocalContext.current
            val dbHelper = remember { NomNomSqliteHelper(context) }
            val navController = rememberNavController()
            val bookingVM: BookingViewModel = viewModel(factory = BookingViewModelFactory(dbHelper))

            MaterialTheme {
                Scaffold(bottomBar = { BottomNavBar(navController) }) { padding ->
                    NavHost(navController, "home", Modifier.padding(padding)) {
                        composable("home") { MainScreen(navController, bookingVM) }
                        composable(route = "search_main?q={q}", arguments = listOf(navArgument("q") { defaultValue = "" })) { backStackEntry ->
                            SearchResultPage(navController, backStackEntry.arguments?.getString("q") ?: "", bookingVM)
                        }
                        composable("sensor_hub") { SensorHubScreen(bookingVM) }
                        composable("cloud_bank") { CloudBankScreen(bookingVM) }
                        composable("saved") { SavedBookingsScreen(navController, bookingVM) }
                        composable("profile") { ProfileScreen(bookingVM) }
                        composable("booking_form") { BookingFormScreen(navController, bookingVM) }
                        composable("summary_screen") { SummaryScreen(navController, bookingVM) }
                        composable("menu_page/{resName}") { backStackEntry ->
                            MenuPage(navController, backStackEntry.arguments?.getString("resName") ?: "", bookingVM)
                        }
                        composable("delivery_form/{food}/{res}/{price}") { backStackEntry ->
                            DeliveryFormScreen(
                                navController,
                                bookingVM,
                                backStackEntry.arguments?.getString("food") ?: "",
                                backStackEntry.arguments?.getString("res") ?: "",
                                backStackEntry.arguments?.getString("price") ?: ""
                            )
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun TopHeader() {

    val gradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF4F46E5), // Rich Indigo
            Color(0xFF6366F1), // Bright Indigo/Blue
            Color(0xFFEC4899)  // Vibrant Pink
        )
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(155.dp) // Cut down from 200.dp to remove the awkward top gap
            .background(gradient)
    ) {

        Box(
            modifier = Modifier
                .fillMaxSize()
                .blur(20.dp)
                .background(Color.White.copy(alpha = 0.05f))
        )


        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp) // Tighter vertical padding to stay compact
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White.copy(alpha = 0.15f)) // Slightly higher opacity for better glass presence
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {

                Column {
                    Text(
                        text = "NOMNOM",
                        color = Color.White,
                        fontSize = 34.sp, // Kept big and impactful but slightly scaled for the shorter card
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.5.sp
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "Small bites, big smiles ✨",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 0.2.sp
                    )
                }


                Text(
                    text = "😋",
                    fontSize = 32.sp,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        }
    }
}

@Composable
fun SearchBarStyled(query: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    OutlinedTextField(
        value = query,
        onValueChange = { text: String -> onQueryChange(text) },
        modifier = Modifier.fillMaxWidth().padding(16.dp, 8.dp),
        placeholder = { Text("Search delicious foods...") },
        leadingIcon = { Icon(Icons.Default.Search, null, tint = Color(0xFF6366F1)) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        shape = RoundedCornerShape(16.dp),
        interactionSource = interactionSource,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color(0xFF6366F1),
            unfocusedBorderColor = Color.LightGray
        )
    )
}

@Composable
fun CityChips() {
    val locs = listOf("KL", "Bangi", "Bangsar", "Subang", "Nilai", "Ipoh", "Melaka")
    LazyRow(contentPadding = PaddingValues(16.dp)) {
        items(locs) { city ->
            val chipInteractionSource = remember { MutableInteractionSource() }
            AssistChip(
                onClick = {},
                label = { Text(text = city, fontSize = 14.sp) },
                modifier = Modifier.padding(end = 8.dp),
                shape = RoundedCornerShape(12.dp),
                interactionSource = chipInteractionSource
            )
        }
    }
}

@Composable
fun PromotionalDeals() {
    val promos = listOf(
        Triple("https://images.unsplash.com/photo-1504674900247-0877df9cc836?w=600", "50% OFF Western Feasts", "Valid until Friday"),
        Triple("https://images.unsplash.com/photo-1565299624946-b28f40a0ae38?w=600", "Buy 1 Free 1 Pizzas", "Teatime Specials")
    )
    Column(Modifier.padding(vertical = 8.dp)) {
        Text("Promotional Deals 🔥", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 16.dp))
        LazyRow(contentPadding = PaddingValues(16.dp)) {
            items(promos) { item ->
                Card(modifier = Modifier.width(280.dp).height(150.dp).padding(end = 16.dp), shape = RoundedCornerShape(20.dp)) {
                    Box {
                        AsyncImage(item.first, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.7f)))))
                        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                            Text(item.second, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(item.third, color = Color.White.copy(0.8f), fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FoodCategories() {
    val cats = listOf(
        "Malay" to "https://foreignfork.com/wp-content/uploads/2025/10/Feature-Image-Nasi-Lemak-25.jpg",
        "Japanese" to "https://images.stockcake.com/public/a/5/8/a58f1cfe-fe92-4c01-8618-99c0f479a7f0_large/delicious-sushi-platter-stockcake.jpg",
        "Western" to "https://images.unsplash.com/photo-1555939594-58d7cb561ad1?w=800"
    )
    Column(Modifier.padding(vertical = 8.dp)) {
        Text("Explore Categories 😋", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 16.dp))
        LazyRow(contentPadding = PaddingValues(16.dp)) {
            items(cats) { pair ->
                Card(Modifier.size(110.dp).padding(end = 12.dp), shape = RoundedCornerShape(20.dp)) {
                    Box {
                        AsyncImage(pair.second, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(0.4f)))
                        Text(pair.first, color = Color.White, modifier = Modifier.align(Alignment.Center), fontWeight = FontWeight.Black, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun BottomNavBar(navController: NavController) {
    val backStack by navController.currentBackStackEntryAsState()
    NavigationBar(containerColor = Color.White) {
        val items = listOf(
            Triple("home", Icons.Default.Home, "Home"),
            Triple("sensor_hub", Icons.Default.CameraAlt, "Sensors"),
            Triple("cloud_bank", Icons.Default.CloudDone, "Cloud"),
            Triple("saved", Icons.Default.Favorite, "Activity"),
            Triple("profile", Icons.Default.Person, "Profile")
        )
        items.forEach { (route, icon, label) ->
            val barInteractionSource = remember { MutableInteractionSource() }
            NavigationBarItem(
                selected = backStack?.destination?.route?.startsWith(route) == true,
                onClick = { navController.navigate(route) { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true } },
                icon = { Icon(icon, null) },
                label = { Text(label, fontSize = 11.sp) },
                interactionSource = barInteractionSource,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color(0xFF6366F1),
                    selectedTextColor = Color(0xFF6366F1),
                    indicatorColor = Color(0xFFEEF2FF)
                )
            )
        }
    }
}

@Composable
fun MainScreen(navController: NavController, viewModel: BookingViewModel) {
    var searchQuery by remember { mutableStateOf("") }
    val mainGradient = Brush.verticalGradient(listOf(Color(0xFFEDE9FE), Color(0xFFE0E7FF), Color.White))

    LazyColumn(modifier = Modifier.fillMaxSize().background(mainGradient)) {
        item { TopHeader() }
        item {
            SearchBarStyled(searchQuery, { text: String -> searchQuery = text }, {
                if (searchQuery.isNotBlank()) navController.navigate("search_main?q=$searchQuery")
            })
        }
        item { CityChips() }
        item { PromotionalDeals() }
        item { FoodCategories() }
        item {
            Text("All Restaurants 🏪", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.padding(16.dp))
        }
        items(restaurantList) { res ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(16.dp, 8.dp).clickable { navController.navigate("menu_page/${res.name}") },
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(4.dp)
            ) {
                Column {
                    AsyncImage(res.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(160.dp))
                    Column(Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(res.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.Black)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Star, null, tint = Color(0xFFFFB300), modifier = Modifier.size(18.dp))
                                Text(res.rating, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                        Text("${res.category} • ${res.distance} • ${res.location}", fontSize = 13.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun SearchResultPage(navController: NavController, query: String, viewModel: BookingViewModel) {
    val filtered = restaurantList.filter { it.name.contains(query, ignoreCase = true) || it.category.contains(query, ignoreCase = true) }
    Column(Modifier.fillMaxSize().background(Color(0xFFF8F9FF))) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(Icons.Default.ArrowBack, null, tint = Color(0xFF6366F1))
            }
            Text("Results for '$query'", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
        }
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No matching places found.")
            }
        } else {
            LazyColumn {
                items(filtered) { res ->
                    Card(
                        Modifier.fillMaxWidth().padding(16.dp, 8.dp).clickable { navController.navigate("menu_page/${res.name}") },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            AsyncImage(res.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(80.dp).clip(RoundedCornerShape(14.dp)))
                            Column(Modifier.padding(start = 16.dp)) {
                                Text(res.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(res.category, fontSize = 13.sp, color = Color.Gray)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MenuPage(navController: NavController, resName: String, viewModel: BookingViewModel) {
    val target = restaurantList.find { it.name == resName } ?: return
    val btnInteractionSource = remember { MutableInteractionSource() }
    LazyColumn(Modifier.fillMaxSize().background(Color(0xFFF8F9FF))) {
        item {
            Box(Modifier.fillMaxWidth().height(220.dp)) {
                AsyncImage(target.imageUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                IconButton(onClick = { navController.popBackStack() }, modifier = Modifier.padding(16.dp).background(Color.White.copy(0.8f), CircleShape)) {
                    Icon(Icons.Default.ArrowBack, null, tint = Color.Black)
                }
            }
        }
        item {
            Column(Modifier.padding(24.dp)) {
                Text(target.name, fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color.Black)
                Text(target.description, fontSize = 14.sp, color = Color.DarkGray, modifier = Modifier.padding(top = 8.dp))
                Button(
                    onClick = { viewModel.setBookingDetails(target.name, target.imageUrl); navController.navigate("booking_form") },
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    interactionSource = btnInteractionSource,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
                ) {
                    Icon(Icons.Default.DateRange, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Book a Dine-In Table", fontWeight = FontWeight.Bold)
                }
            }
        }
        item { Text("Menu Items 🍽️", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
        items(target.menuItems) { dish ->
            Card(
                Modifier.fillMaxWidth().padding(16.dp, 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(dish.image, null, contentScale = ContentScale.Crop, modifier = Modifier.size(75.dp).clip(RoundedCornerShape(12.dp)))
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(dish.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(dish.price, color = Color(0xFF6366F1), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    IconButton(
                        onClick = { navController.navigate("delivery_form/${dish.name}/${target.name}/${dish.price}") },
                        modifier = Modifier.background(Color(0xFFEEF2FF), CircleShape)
                    ) {
                        Icon(Icons.Default.ArrowForward, null, tint = Color(0xFF6366F1))
                    }
                }
            }
        }
    }
}

@Composable
fun SensorHubScreen(viewModel: BookingViewModel) {
    val state = viewModel.uiState
    val context = LocalContext.current
    val scanner = remember { GmsBarcodeScanning.getClient(context) }
    val btnInteractionSource1 = remember { MutableInteractionSource() }
    val btnInteractionSource2 = remember { MutableInteractionSource() }

    Column(Modifier.fillMaxSize().background(Color(0xFFF8F9FF)).padding(24.dp)) {
        Text("Hardware Sensors 📌", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.Black)
        Text("Scan Android Hardware barcode scanning for SDG 2 Rescue targets", fontSize = 13.sp, color = Color.Gray)
        Spacer(Modifier.height(20.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)) {
            Column(Modifier.padding(20.dp)) {
                Text("Live Barcode Scanner Camera View", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        scanner.startScan()
                            .addOnSuccessListener { barcode ->
                                val rawValue = barcode.rawValue ?: ""
                                if (rawValue.isNotBlank()) {
                                    viewModel.processCameraSensorCapture(rawValue)
                                }
                            }
                            .addOnFailureListener { Toast.makeText(context, "Scanning Aborted or Failed", Toast.LENGTH_SHORT).show() }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    interactionSource = btnInteractionSource1,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Trigger Device Hardware Camera", fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        if (state.isFetchingApi) {
            CircularProgressIndicator(color = Color(0xFF6366F1), modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        state.fetchedApiProduct?.let { product ->
            Card(
                modifier = Modifier.fillMaxWidth().animateContentSize(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFEEF2FF))
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("API FETCHED RESULTS (Network Live Verification)", color = Color(0xFF4F46E5), fontWeight = FontWeight.Black, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Product: ${product.productName}", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Barcode: ${product.barcode} | Cat: ${product.standardCategory}", fontSize = 13.sp, color = Color.DarkGray)
                    Text("Shelf Life Duration: ${product.expiryDurationDays} Days", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFFEC4899))
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { viewModel.saveProductToLocalPersistenceRoom() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        interactionSource = btnInteractionSource2,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899))
                    ) {
                        Icon(Icons.Default.Save, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Save to Local SQLite Fridge")
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Local Fridge Inventory (SQLite)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
            items(state.localRoomMockFridgeItems) { item ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(item["name"] ?: "", fontWeight = FontWeight.Bold)
                            Text("Barcode: ${item["barcode"]}", fontSize = 12.sp, color = Color.Gray)
                        }
                        Text(item["expiry"] ?: "", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun CloudBankScreen(viewModel: BookingViewModel) {
    val state = viewModel.uiState
    var donationName by remember { mutableStateOf("") }
    var inputBarcode by remember { mutableStateOf("") }
    val txtInteractionSource1 = remember { MutableInteractionSource() }
    val txtInteractionSource2 = remember { MutableInteractionSource() }
    val btnInteractionSource = remember { MutableInteractionSource() }

    Column(Modifier.fillMaxSize().background(Color(0xFFF8F9FF)).padding(24.dp)) {
        Text("Firebase Cloud Rescues ☁️", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.Black)
        Text("Synchronize surplus food rescue points directly into Firestore", fontSize = 13.sp, color = Color.Gray)
        Spacer(Modifier.height(16.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(Modifier.padding(20.dp)) {
                Text("Donate Food Surplus Item", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = donationName,
                    onValueChange = { text: String -> donationName = text },
                    label = { Text("Item Name") },
                    interactionSource = txtInteractionSource1,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = inputBarcode,
                    onValueChange = { text: String -> inputBarcode = text },
                    label = { Text("Barcode String ID") },
                    interactionSource = txtInteractionSource2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = {
                        if (donationName.isNotBlank() && inputBarcode.isNotBlank()) {
                            viewModel.pushDonationToFirebaseCloud(donationName, inputBarcode)
                            donationName = ""
                            inputBarcode = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    interactionSource = btnInteractionSource,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
                ) {
                    Icon(Icons.Default.CloudUpload, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Push Payload to Cloud", fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Global Live Actions Stream", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            IconButton(onClick = { viewModel.refreshData() }) { Icon(Icons.Default.Refresh, null, tint = Color(0xFF6366F1)) }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.cloudDonatedItems) { cloudItem ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(45.dp).background(Color(0xFFEC4899).copy(0.1f), CircleShape), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.CloudDone, null, tint = Color(0xFFEC4899), modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.padding(start = 16.dp)) {
                            Text(cloudItem["productName"] ?: "Unknown Rescue", fontWeight = FontWeight.Bold)
                            Text("Code: ${cloudItem["barcode"]} | Status: ${cloudItem["status"]}", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun SavedBookingsScreen(navController: NavController, viewModel: BookingViewModel) {
    val state = viewModel.uiState
    val context = LocalContext.current

    var showDeleteDialog by remember { mutableStateOf(false) }
    var itemToDeleteId by remember { mutableStateOf("") }
    var isOrderDelete by remember { mutableStateOf(true) }

    var showPaymentSheet by remember { mutableStateOf(false) }
    var paymentTitle by remember { mutableStateOf("") }
    var paymentSubtitle by remember { mutableStateOf("") }
    var paymentBasePrice by remember { mutableStateOf("") }
    var restaurantCity by remember { mutableStateOf("") }
    var deliveryAddress by remember { mutableStateOf("") }
    var isTableBookingFlow by remember { mutableStateOf(false) }

    var showSuccessDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Confirm Cancel") },
            text = { Text("Are you sure you want to cancel this ${if (isOrderDelete) "order" else "booking"}?") },
            confirmButton = {
                TextButton(onClick = {
                    if (isOrderDelete) viewModel.removeOrder(itemToDeleteId) else viewModel.removeBooking(itemToDeleteId)
                    showDeleteDialog = false
                    Toast.makeText(context, "Cancelled successfully", Toast.LENGTH_SHORT).show()
                }) { Text("Yes, Confirm", color = Color.Red) }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("No") } }
        )
    }

    if (showSuccessDialog) {
        AlertDialog(
            onDismissRequest = { showSuccessDialog = false },
            confirmButton = {
                Button(
                    onClick = { showSuccessDialog = false },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)) // Gorgeous Emerald Green
                ) {
                    Text("Awesome!", fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            title = null,
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Aesthetic Circle Icon Badge
                    Box(
                        modifier = Modifier
                            .size(70.dp)
                            .background(Color(0xDDE6F4EA), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(45.dp)
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Payment Successful!", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color(0xFF1F2937))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = if (isTableBookingFlow) "Your table is fully locked in and reserved. See you there! 🍽️✨" else "Your order has been pushed to the kitchen pipeline. Get ready to feast! 😋🛵",
                        fontSize = 14.sp,
                        color = Color.Gray,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }
            },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color.White
        )
    }

    if (showPaymentSheet) {
        AlertDialog(
            onDismissRequest = { showPaymentSheet = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Payment, contentDescription = null, tint = Color(0xFF6366F1))
                    Spacer(Modifier.width(8.dp))
                    Text("Payment Procedure", fontWeight = FontWeight.Black)
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text("Transaction Context:", fontSize = 11.sp, color = Color.Gray, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                    Text(paymentTitle, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                    Text(paymentSubtitle, fontSize = 14.sp, color = Color.DarkGray, modifier = Modifier.padding(bottom = 12.dp))

                    val rawPriceString = paymentBasePrice.replace("RM", "").trim()
                    val priceVal = rawPriceString.toDoubleOrNull() ?: 0.0

                    val sstPercentage: Double
                    val additionalFee: Double
                    val feeLabel: String
                    val statusTagText: String
                    val statusTagBg: Color
                    val statusTagContent: Color
                    val statusIcon: androidx.compose.ui.graphics.vector.ImageVector

                    if (isTableBookingFlow) {
                        sstPercentage = 5.0 // Standard Restaurant Dine-in Service Tax
                        additionalFee = 3.50 // Fixed Table Reservation/Amenity Fee
                        feeLabel = "Table Reservation Fee"
                        statusTagText = "Dine-In Reservation ($sstPercentage% Service SST)"
                        statusTagBg = Color(0xFFE8F0FE) // Light Aesthetic Blue
                        statusTagContent = Color(0xFF1A73E8)
                        statusIcon = Icons.Default.Restaurant
                    } else {
                        val isNearBy = deliveryAddress.contains(restaurantCity, ignoreCase = true) || restaurantCity.isBlank()
                        sstPercentage = if (isNearBy) 2.0 else 6.0
                        additionalFee = if (isNearBy) 2.00 else 7.00
                        feeLabel = "Delivery Fee"
                        statusTagText = if (isNearBy) "Near Zone Delivery ($sstPercentage% SST)" else "Far Zone Delivery ($sstPercentage% SST)"
                        statusTagBg = if (isNearBy) Color(0xFFE6F4EA) else Color(0xFFFCE8E6)
                        statusTagContent = if (isNearBy) Color(0xFF137333) else Color(0xFFC5221F)
                        statusIcon = if (isNearBy) Icons.Default.DirectionsWalk else Icons.Default.DirectionsCar
                    }

                    val sstTax = priceVal * (sstPercentage / 100.0)
                    val grandTotal = priceVal + sstTax + additionalFee

                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = statusTagBg)
                    ) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(statusIcon, null, tint = statusTagContent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(statusTagText, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = statusTagContent)
                        }
                    }

                    HorizontalDivider(color = Color.LightGray, thickness = 0.5.dp)
                    Spacer(Modifier.height(12.dp))

                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween) {
                        Text(if(isTableBookingFlow) "Table Deposit Subtotal" else "Food Items Subtotal", color = Color.Gray)
                        Text("RM ${String.format("%.2f", priceVal)}", fontWeight = FontWeight.Medium)
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween) {
                        Text("SST Tax ($sstPercentage%)", color = Color.Gray)
                        Text("RM ${String.format("%.2f", sstTax)}", fontWeight = FontWeight.Medium)
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween) {
                        Text(feeLabel, color = Color.Gray)
                        Text("RM ${String.format("%.2f", additionalFee)}", fontWeight = FontWeight.Medium)
                    }

                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider(color = Color.LightGray, thickness = 1.dp)
                    Spacer(Modifier.height(12.dp))

                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text("Total Amount Due", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("RM ${String.format("%.2f", grandTotal)}", fontWeight = FontWeight.Black, color = Color(0xFF6366F1), fontSize = 22.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPaymentSheet = false
                        showSuccessDialog = true // Pop up our new aesthetic message window!
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
                ) {
                    Text("Proceed to Pay", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPaymentSheet = false }, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancel Transaction", color = Color.Gray)
                }
            }
        )
    }

    // Main Layout View Container
    LazyColumn(Modifier.fillMaxSize().padding(16.dp)) {
        item { Text("My Activity History", fontWeight = FontWeight.Black, fontSize = 28.sp) }

        // Section A: Food Orders List
        item { Text("Orders", fontWeight = FontWeight.Bold, color = Color(0xFF6366F1), modifier = Modifier.padding(top = 16.dp), fontSize = 20.sp) }
        items(state.confirmedOrders) { order ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clickable {
                        val matchingRes = restaurantList.find { it.name == order.restaurantName }
                        restaurantCity = matchingRes?.location ?: "Kuala Lumpur"
                        deliveryAddress = order.address

                        isTableBookingFlow = false // Triggers delivery calculation layout
                        paymentTitle = order.foodName
                        paymentSubtitle = "From ${order.restaurantName}\nMerchant: $restaurantCity • Delivery: $deliveryAddress"
                        paymentBasePrice = order.price
                        showPaymentSheet = true
                    },
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(order.foodName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(order.restaurantName, fontSize = 14.sp, color = Color.Gray)
                        Text("Receiver: ${order.customerName}", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("Deliver to: ${order.address}", fontSize = 14.sp, color = Color.DarkGray)
                    }
                    Text(order.price, fontWeight = FontWeight.Black, color = Color(0xFF6366F1), fontSize = 18.sp)
                    IconButton(onClick = { itemToDeleteId = order.id; isOrderDelete = true; showDeleteDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color.Gray, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }

        // Section B: Table Bookings List
        item { Text("Table Bookings", fontWeight = FontWeight.Bold, color = Color(0xFFEC4899), modifier = Modifier.padding(top = 16.dp), fontSize = 20.sp) }
        items(state.confirmedBookings) { booking ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clickable {
                        isTableBookingFlow = true // Triggers Dine-in Service Charge layout
                        paymentTitle = "Table Reservation: ${booking.restaurantName}"
                        paymentSubtitle = "Reserved for ${booking.customerName}\nSession Timing: ${booking.bookingDate}"
                        paymentBasePrice = "RM 10.00" // Standard local booking security deposit
                        showPaymentSheet = true
                    },
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(booking.restaurantName, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("Reserved for: ${booking.customerName} on ${booking.bookingDate}", fontSize = 15.sp, color = Color.DarkGray)
                    }
                    IconButton(onClick = { itemToDeleteId = booking.id; isOrderDelete = false; showDeleteDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color.Gray, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}


@Composable
fun BookingFormScreen(navController: NavController, viewModel: BookingViewModel) {
    val state = viewModel.uiState
    val txtInteractionSource1 = remember { MutableInteractionSource() }
    val txtInteractionSource2 = remember { MutableInteractionSource() }
    val btnInteractionSource = remember { MutableInteractionSource() }

    Column(Modifier.fillMaxSize().background(Color(0xFFF8F9FF)).padding(24.dp)) {
        Text("Dine-In Booking 📆", fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text("Restaurant: ${state.selectedRestaurant}", fontSize = 15.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = state.customerName,
            onValueChange = { text: String -> viewModel.updateName(text) },
            label = { Text("Your Full Name") },
            interactionSource = txtInteractionSource1,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = state.bookingDate,
            onValueChange = { text: String -> viewModel.updateDate(text) },
            label = { Text("Date & Time Slots (e.g. 15th April, 7PM)") },
            interactionSource = txtInteractionSource2,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = {
                if (state.customerName.isNotBlank() && state.bookingDate.isNotBlank()) {
                    viewModel.confirmTableBooking()
                    navController.navigate("summary_screen")
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            interactionSource = btnInteractionSource,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
        ) {
            Text("Confirm Reservation Action", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun DeliveryFormScreen(navController: NavController, viewModel: BookingViewModel, food: String, restaurant: String, price: String) {
    var customerNameInput by remember { mutableStateOf("") }
    var addressInput by remember { mutableStateOf("") }
    val txtInteractionSource1 = remember { MutableInteractionSource() }
    val txtInteractionSource2 = remember { MutableInteractionSource() }
    val btnInteractionSource = remember { MutableInteractionSource() }

    Column(Modifier.fillMaxSize().background(Color(0xFFF8F9FF)).padding(24.dp)) {
        Text("Instant Food Order 🛵", fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text("Item: $food ($price) from $restaurant", fontSize = 14.sp, color = Color.DarkGray, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = customerNameInput,
            onValueChange = { text: String -> customerNameInput = text },
            label = { Text("Receiver's Name") },
            interactionSource = txtInteractionSource1,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = addressInput,
            onValueChange = { text: String -> addressInput = text },
            label = { Text("Full Delivery Destination Address") },
            interactionSource = txtInteractionSource2,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = {
                if (customerNameInput.isNotBlank() && addressInput.isNotBlank()) {
                    viewModel.confirmFoodOrder(food, restaurant, customerNameInput, addressInput, price)
                    navController.navigate("summary_screen")
                }
            },
            modifier = Modifier.fillMaxWidth().height(50.dp),
            shape = RoundedCornerShape(12.dp),
            interactionSource = btnInteractionSource,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899))
        ) {
            Text("Submit Delivery Order", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SummaryScreen(navController: NavController, viewModel: BookingViewModel) {
    val state = viewModel.uiState
    val bgGradient = Brush.verticalGradient(listOf(Color(0xFF6366F1), Color(0xFFEC4899)))
    val funMessages = listOf("Noms Confirmed! 😋", "Nom-tastic! ✨", "Cravings: Locked In! 🍕", "Officially Nom-worthy! 🌟")
    val randomSuccess = remember { funMessages.random() }

    Box(Modifier.fillMaxSize().background(bgGradient), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(24.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Color.White).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.CheckCircle, null, Modifier.size(80.dp), tint = Color(0xFF4CAF50))
            Spacer(Modifier.height(16.dp))
            Text(text = randomSuccess, fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.Black)
            Text("Your request has been processed.", fontSize = 14.sp, color = Color.Gray)

            HorizontalDivider(Modifier.padding(vertical = 24.dp), thickness = 1.dp, color = Color.LightGray)

            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                Text("RESTAURANT", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Text(state.selectedRestaurant, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)

                Spacer(Modifier.height(16.dp))

                Text("TRANSACTION DETAILS", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Text(state.lastActionSummary, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp)

                Spacer(Modifier.height(16.dp))

                Text("STATUS / TOTAL", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Text(state.lastActionPrice, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color(0xFF6366F1))
            }

            Spacer(Modifier.height(32.dp))

            Button(
                onClick = { navController.navigate("home") { popUpTo("home") { inclusive = true } } },
                modifier = Modifier.fillMaxWidth().height(55.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
            ) { Text("Back to Home", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun ProfileScreen(viewModel: BookingViewModel) {
    val state = viewModel.uiState
    var isEditing by remember { mutableStateOf(false) }
    val profileGradient = Brush.verticalGradient(listOf(Color(0xFF6366F1), Color(0xFFEC4899)))

    val isEmailValid = state.userEmail.contains("@") && state.userEmail.contains(".")
    val isPhoneValid = state.userPhone.length >= 10 && state.userPhone.all { it.isDigit() || it == '-' }

    Column(Modifier.fillMaxSize().background(Color(0xFFF8F9FF)).verticalScroll(rememberScrollState())) {
        Box(modifier = Modifier.fillMaxWidth().height(200.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) { drawRect(brush = profileGradient) }
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(Modifier.size(100.dp), shape = CircleShape, color = Color.White, shadowElevation = 8.dp) {
                    Icon(Icons.Default.Person, null, Modifier.padding(20.dp).size(60.dp), tint = Color(0xFF6366F1))
                }
                Spacer(Modifier.height(10.dp))
                Text(state.customerName.ifBlank { "NomNom Hero" }, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize().offset(y = (-30).dp),
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = Color.White
        ) {
            Column(Modifier.padding(24.dp)) {
                if (isEditing) {
                    Text("Edit Personal Details", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF6366F1))
                    Spacer(Modifier.height(20.dp))

                    OutlinedTextField(state.customerName, { viewModel.updateName(it) }, label = { Text("Full Name") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
                    Spacer(Modifier.height(16.dp))

                    OutlinedTextField(
                        value = state.userEmail,
                        onValueChange = { viewModel.updateEmail(it) },
                        label = { Text("Email Address") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        isError = !isEmailValid && state.userEmail.isNotEmpty()
                    )
                    if (!isEmailValid && state.userEmail.isNotEmpty()) {
                        Text("Please enter a valid email address", color = Color.Red, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
                    }
                    Spacer(Modifier.height(16.dp))

                    OutlinedTextField(
                        value = state.userPhone,
                        onValueChange = { viewModel.updatePhone(it) },
                        label = { Text("Phone Number") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        isError = !isPhoneValid && state.userPhone.isNotEmpty()
                    )
                    if (!isPhoneValid && state.userPhone.isNotEmpty()) {
                        Text("Please enter a correct phone number", color = Color.Red, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
                    }

                    Button(
                        onClick = { isEditing = false },
                        enabled = isEmailValid && isPhoneValid && state.customerName.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp).height(55.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
                    ) { Text("Save Profile", fontWeight = FontWeight.Bold, fontSize = 16.sp) }

                } else {
                    ProfileDetailItem("NAME", state.customerName.ifBlank { "Not Set" }, Icons.Default.Person)
                    ProfileDetailItem("EMAIL", state.userEmail.ifBlank { "Not Set" }, Icons.Default.Email)
                    ProfileDetailItem("PHONE", state.userPhone.ifBlank { "Not Set" }, Icons.Default.Phone)

                    Button(
                        onClick = { isEditing = true },
                        modifier = Modifier.fillMaxWidth().padding(top = 24.dp).height(50.dp),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF6366F1)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF6366F1))
                    ) { Text("Edit Profile", fontWeight = FontWeight.Bold) }
                }

                Spacer(Modifier.height(40.dp))
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFFFDF2F8))) {
                    Column(Modifier.padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("😋", fontSize = 24.sp)
                            Spacer(Modifier.width(10.dp))
                            Text("NomNom", fontWeight = FontWeight.Black, color = Color(0xFFEC4899), fontSize = 18.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("NomNom — small bites, big smiles", fontSize = 13.sp, color = Color.DarkGray, lineHeight = 20.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileDetailItem(label: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Row(Modifier.fillMaxWidth().padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(40.dp).background(Color(0xFFF0F2FF), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(18.dp), tint = Color(0xFF6366F1))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(label, fontSize = 11.sp, color = Color.Gray, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
        }
    }
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(Color(0xFFF1F1F1)))
}