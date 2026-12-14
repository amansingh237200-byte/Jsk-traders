package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.auth.AuthScreen
import com.example.auth.signOut
import com.example.data.model.OrderStatus
import com.example.data.repository.JskRepository
import com.example.ui.screens.AccountSheet
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.CheckoutSheet
import com.example.ui.screens.OrdersScreen
import com.example.ui.theme.JskTradersTheme
import com.example.ui.viewmodel.JskMainViewModel
import com.example.ui.viewmodel.UiEvent
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

const val ROUTE_CATALOG = "catalog"
const val ROUTE_ORDERS = "orders"
const val ROUTE_ADMIN = "admin"

private data class NavDestination(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
)

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      JskTradersTheme {
        AppNavigation()
      }
    }
  }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
  var currentUser by remember { mutableStateOf(auth.currentUser) }

  DisposableEffect(auth) {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
      currentUser = firebaseAuth.currentUser
    }
    auth.addAuthStateListener(listener)
    onDispose { auth.removeAuthStateListener(listener) }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(
      onAuthSuccess = {
        currentUser = auth.currentUser
      }
    )
  } else {
    key(user.uid) {
      JskMainShell(
        currentUserId = user.uid,
        userEmail = user.email.orEmpty(),
        userDisplayName = user.displayName.orEmpty().ifBlank { "JSK Customer" },
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JskMainShell(
  currentUserId: String,
  userEmail: String,
  userDisplayName: String,
) {
  val viewModel: JskMainViewModel = viewModel(
    key = currentUserId,
    factory = viewModelFactory {
      initializer {
        val app = checkNotNull(this[APPLICATION_KEY]) {
          "APPLICATION_KEY missing from CreationExtras"
        }
        val databaseId = app.getString(R.string.firestore_database_id)
        val db = FirebaseFirestore.getInstance(databaseId)
        JskMainViewModel(
          repository = JskRepository(db),
          currentUserId = currentUserId,
          userEmail = userEmail,
          userDisplayName = userDisplayName,
        )
      }
    }
  )

  val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
  val productsState by viewModel.productsState.collectAsStateWithLifecycle()
  val filteredProducts by viewModel.filteredProducts.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
  val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
  val stockFilter by viewModel.stockFilter.collectAsStateWithLifecycle()
  val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
  val myOrdersState by viewModel.myOrdersState.collectAsStateWithLifecycle()
  val allOrdersState by viewModel.allOrdersState.collectAsStateWithLifecycle()
  val profile by viewModel.profileState.collectAsStateWithLifecycle()
  val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()

  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_CATALOG

  val snackbarHostState = remember { SnackbarHostState() }
  var showCheckoutSheet by remember { mutableStateOf(false) }
  var showAccountSheet by remember { mutableStateOf(false) }

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
        is UiEvent.OrderPlaced -> {
          showCheckoutSheet = false
          navController.navigate(ROUTE_ORDERS) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
          }
          snackbarHostState.showSnackbar("Order ${event.orderNumber} placed successfully!")
        }
      }
    }
  }

  val destinations = remember(isAdmin) {
    buildList {
      add(
        NavDestination(
          route = ROUTE_CATALOG,
          labelRes = R.string.nav_catalog,
          selectedIcon = Icons.Filled.Storefront,
          unselectedIcon = Icons.Outlined.Storefront,
          testTag = "nav_catalog",
        )
      )
      add(
        NavDestination(
          route = ROUTE_ORDERS,
          labelRes = R.string.nav_orders,
          selectedIcon = Icons.Filled.ReceiptLong,
          unselectedIcon = Icons.Outlined.ReceiptLong,
          testTag = "nav_orders",
        )
      )
      if (isAdmin) {
        add(
          NavDestination(
            route = ROUTE_ADMIN,
            labelRes = R.string.nav_admin,
            selectedIcon = Icons.Filled.AdminPanelSettings,
            unselectedIcon = Icons.Outlined.AdminPanelSettings,
            testTag = "nav_admin",
          )
        )
      }
    }
  }

  val activeOrdersCount = remember(myOrdersState) {
    ((myOrdersState as? UiState.Success)?.data ?: emptyList())
      .count { it.parsedStatus != OrderStatus.DELIVERED && it.parsedStatus != OrderStatus.CANCELLED }
  }

  val pendingAdminCount = remember(allOrdersState) {
    ((allOrdersState as? UiState.Success)?.data ?: emptyList())
      .count { it.parsedStatus == OrderStatus.PENDING }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp

    Scaffold(
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      topBar = {
        TopAppBar(
          title = {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Image(
                painter = painterResource(id = R.drawable.ic_jsk_logo_1797262553205),
                contentDescription = "JSK Traders emblem",
                modifier = Modifier
                  .size(32.dp)
                  .clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
              )
              Text(
                text = when (currentRoute) {
                  ROUTE_ORDERS -> stringResource(R.string.order_history_title)
                  ROUTE_ADMIN -> stringResource(R.string.admin_desk_title)
                  else -> stringResource(R.string.app_name)
                },
                style = MaterialTheme.typography.titleLarge,
              )
            }
          },
          actions = {
            IconButton(
              onClick = { showAccountSheet = true },
              modifier = Modifier.testTag("account_profile_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.AccountCircle,
                contentDescription = "Business account and sign out",
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          },
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
          ),
        )
      },
      bottomBar = {
        if (!useRail) {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
          ) {
            destinations.forEach { dest ->
              val selected = currentRoute == dest.route
              val badgeCount = when (dest.route) {
                ROUTE_ORDERS -> activeOrdersCount
                ROUTE_ADMIN -> pendingAdminCount
                else -> 0
              }
              NavigationBarItem(
                selected = selected,
                onClick = {
                  navController.navigate(dest.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
                icon = {
                  BadgedBox(
                    badge = {
                      if (badgeCount > 0) {
                        Badge { Text(badgeCount.toString()) }
                      }
                    }
                  ) {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = stringResource(dest.labelRes),
                    )
                  }
                },
                label = { Text(stringResource(dest.labelRes)) },
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }
      },
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        if (useRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxHeight(),
          ) {
            Spacer(Modifier.size(12.dp))
            destinations.forEach { dest ->
              val selected = currentRoute == dest.route
              val badgeCount = when (dest.route) {
                ROUTE_ORDERS -> activeOrdersCount
                ROUTE_ADMIN -> pendingAdminCount
                else -> 0
              }
              NavigationRailItem(
                selected = selected,
                onClick = {
                  navController.navigate(dest.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
                icon = {
                  BadgedBox(
                    badge = {
                      if (badgeCount > 0) {
                        Badge { Text(badgeCount.toString()) }
                      }
                    }
                  ) {
                    Icon(
                      imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                      contentDescription = stringResource(dest.labelRes),
                    )
                  }
                },
                label = { Text(stringResource(dest.labelRes)) },
                modifier = Modifier.testTag(dest.testTag),
              )
            }
          }
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
          NavHost(
            navController = navController,
            startDestination = ROUTE_CATALOG,
            modifier = Modifier.fillMaxSize(),
          ) {
            composable(ROUTE_CATALOG) {
              CatalogScreen(
                productsState = productsState,
                filteredProducts = filteredProducts,
                searchQuery = searchQuery,
                selectedCategory = selectedCategory,
                stockFilter = stockFilter,
                cartItems = cartItems,
                isAdmin = isAdmin,
                onSearchQueryChange = viewModel::onSearchQueryChange,
                onCategorySelected = viewModel::onCategorySelected,
                onStockFilterSelected = viewModel::onStockFilterSelected,
                onSetCartQuantity = viewModel::setCartQuantity,
                onOpenCheckout = { showCheckoutSheet = true },
                onSeedStarterCatalog = viewModel::seedStarterCatalog,
              )
            }

            composable(ROUTE_ORDERS) {
              OrdersScreen(
                ordersState = myOrdersState,
                isSubmitting = isSubmitting,
                onCancelOrder = viewModel::cancelOrder,
                onBrowseCatalog = {
                  navController.navigate(ROUTE_CATALOG) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                  }
                },
              )
            }

            composable(ROUTE_ADMIN) {
              if (isAdmin) {
                AdminScreen(
                  allOrdersState = allOrdersState,
                  productsState = productsState,
                  isSubmitting = isSubmitting,
                  onUpdateOrderStatus = viewModel::updateOrderStatus,
                  onAdjustStock = viewModel::adjustStock,
                  onUpsertProduct = viewModel::upsertProduct,
                  onSeedStarterCatalog = viewModel::seedStarterCatalog,
                )
              }
            }
          }
        }
      }
    }
  }

  if (showCheckoutSheet && cartItems.isNotEmpty()) {
    CheckoutSheet(
      cartItems = cartItems,
      profile = profile,
      defaultName = userDisplayName,
      isSubmitting = isSubmitting,
      onSetQuantity = viewModel::setCartQuantity,
      onPlaceOrder = viewModel::placeOrder,
      onDismiss = { showCheckoutSheet = false },
    )
  }

  if (showAccountSheet) {
    AccountSheet(
      profile = profile,
      userEmail = userEmail,
      defaultName = userDisplayName,
      isAdmin = isAdmin,
      isSubmitting = isSubmitting,
      onSaveProfile = { name, phone, biz, addr ->
        viewModel.saveProfile(name, phone, biz, addr) {
          showAccountSheet = false
        }
      },
      onSignOut = {
        showAccountSheet = false
        signOut(credentialManager = credentialManager, scope = scope)
      },
      onDismiss = { showAccountSheet = false },
    )
  }
}
