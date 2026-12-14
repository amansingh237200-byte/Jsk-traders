package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CartItem
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.StockStatus
import com.example.data.model.UserProfile
import com.example.data.repository.JskRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

enum class StockFilter(val label: String) {
  ALL("All Stock"),
  IN_STOCK("In Stock"),
  LOW_STOCK("Low Stock"),
}

sealed interface UiEvent {
  data class ShowMessage(val message: String) : UiEvent
  data class OrderPlaced(val orderNumber: String) : UiEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class JskMainViewModel(
  private val repository: JskRepository,
  val currentUserId: String,
  val userEmail: String,
  val userDisplayName: String,
) : ViewModel() {

  private val _isAdmin = MutableStateFlow(false)
  val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

  private val _searchQuery = MutableStateFlow("")
  val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

  private val _selectedCategory = MutableStateFlow<ProductCategory?>(null)
  val selectedCategory: StateFlow<ProductCategory?> = _selectedCategory.asStateFlow()

  private val _stockFilter = MutableStateFlow(StockFilter.ALL)
  val stockFilter: StateFlow<StockFilter> = _stockFilter.asStateFlow()

  private val _cartQuantities = MutableStateFlow<Map<String, Int>>(emptyMap())

  private val _isSubmitting = MutableStateFlow(false)
  val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

  private val _events = MutableSharedFlow<UiEvent>()
  val events = _events.asSharedFlow()

  private var hasAttemptedSeed = false

  val productsState: StateFlow<UiState<List<Product>>> = repository.observeProducts()
    .map<List<Product>, UiState<List<Product>>> { UiState.Success(it) }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      Log.w(TAG, "Error observing products", rootError)
      emit(UiState.Error(rootError.message ?: "Failed to load catalog"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val myOrdersState: StateFlow<UiState<List<Order>>> = repository.observeMyOrders(currentUserId)
    .map<List<Order>, UiState<List<Order>>> { UiState.Success(it) }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      Log.w(TAG, "Error observing user orders", rootError)
      emit(UiState.Error(rootError.message ?: "Failed to load order history"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val allOrdersState: StateFlow<UiState<List<Order>>> = _isAdmin
    .flatMapLatest { admin ->
      if (!admin) {
        flowOf<UiState<List<Order>>>(UiState.Success(emptyList()))
      } else {
        repository.observeAllOrders()
          .map<List<Order>, UiState<List<Order>>> { UiState.Success(it) }
          .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing all orders", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load admin orders"))
          }
      }
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  val profileState: StateFlow<UserProfile?> = repository.observeUserProfile(currentUserId)
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      emit(null)
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = null,
    )

  val filteredProducts: StateFlow<List<Product>> = combine(
    productsState,
    _searchQuery,
    _selectedCategory,
    _stockFilter,
  ) { state, query, category, stockFilter ->
    val all = (state as? UiState.Success)?.data ?: emptyList()
    val normalized = query.trim().lowercase()
    all.filter { product ->
      val matchesCategory = category == null || product.parsedCategory == category
      val matchesStock = when (stockFilter) {
        StockFilter.ALL -> true
        StockFilter.IN_STOCK -> product.stockStatus == StockStatus.IN_STOCK
        StockFilter.LOW_STOCK -> product.stockStatus == StockStatus.LOW_STOCK
      }
      val matchesQuery = normalized.isEmpty() ||
        product.name.lowercase().contains(normalized) ||
        product.sku.lowercase().contains(normalized) ||
        product.category.lowercase().contains(normalized) ||
        product.description.lowercase().contains(normalized)
      product.active && matchesCategory && matchesStock && matchesQuery
    }
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
    initialValue = emptyList(),
  )

  val cartItems: StateFlow<List<CartItem>> = combine(
    productsState,
    _cartQuantities,
  ) { state, quantities ->
    val productsById = ((state as? UiState.Success)?.data ?: emptyList()).associateBy { it.id }
    quantities.mapNotNull { (productId, qty) ->
      val prod = productsById[productId] ?: return@mapNotNull null
      if (!prod.active || prod.stockQty <= 0L || qty <= 0) return@mapNotNull null
      val clampedQty = qty.coerceAtMost(prod.stockQty.toInt())
      CartItem(product = prod, quantity = clampedQty)
    }
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
    initialValue = emptyList(),
  )

  init {
    val user = Firebase.auth.currentUser
    if (user != null && user.uid == currentUserId) {
      viewModelScope.launch {
        repository.ensureUserProfile(user)
        val admin = repository.checkIsAdmin(user)
        _isAdmin.value = admin
      }
    }

    viewModelScope.launch {
      combine(_isAdmin, productsState) { admin, state -> admin to state }
        .collect { (admin, state) ->
          if (admin && !hasAttemptedSeed && state is UiState.Success && state.data.isEmpty()) {
            hasAttemptedSeed = true
            repository.seedStarterCatalogIfEmpty()
          }
        }
    }
  }

  fun onSearchQueryChange(query: String) {
    _searchQuery.value = query
  }

  fun onCategorySelected(category: ProductCategory?) {
    _selectedCategory.value = category
  }

  fun onStockFilterSelected(filter: StockFilter) {
    _stockFilter.value = filter
  }

  fun setCartQuantity(product: Product, newQuantity: Int) {
    if (product.stockQty <= 0L && newQuantity > 0) return
    val clamped = newQuantity.coerceIn(0, product.stockQty.toInt().coerceAtMost(500))
    _cartQuantities.update { current ->
      if (clamped == 0) {
        current - product.id
      } else {
        if (current.size >= 25 && !current.containsKey(product.id)) {
          viewModelScope.launch {
            _events.emit(UiEvent.ShowMessage("Maximum 25 distinct products per order."))
          }
          current
        } else {
          current + (product.id to clamped)
        }
      }
    }
  }

  fun clearCart() {
    _cartQuantities.value = emptyMap()
  }

  fun placeOrder(
    customerName: String,
    customerPhone: String,
    deliveryAddress: String,
    paymentMethod: PaymentMethod,
    notes: String,
  ) {
    val items = cartItems.value
    if (items.isEmpty()) {
      viewModelScope.launch { _events.emit(UiEvent.ShowMessage("Your cart is empty.")) }
      return
    }
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = repository.placeOrder(
        cartItems = items,
        customerName = customerName,
        customerEmail = userEmail,
        customerPhone = customerPhone,
        deliveryAddress = deliveryAddress,
        paymentMethod = paymentMethod,
        notes = notes,
      )
      _isSubmitting.value = false
      result.fold(
        onSuccess = { orderNumber ->
          clearCart()
          _events.emit(UiEvent.OrderPlaced(orderNumber))
        },
        onFailure = { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to place order."))
        },
      )
    }
  }

  fun cancelOrder(orderId: String) {
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = repository.cancelMyOrder(orderId)
      _isSubmitting.value = false
      result.fold(
        onSuccess = { _events.emit(UiEvent.ShowMessage("Order cancelled.")) },
        onFailure = { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Could not cancel order."))
        },
      )
    }
  }

  fun updateOrderStatus(
    orderId: String,
    newStatus: OrderStatus,
    adminNote: String,
    restoreStockOnCancel: Boolean,
  ) {
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = repository.updateOrderStatus(orderId, newStatus, adminNote, restoreStockOnCancel)
      _isSubmitting.value = false
      result.fold(
        onSuccess = {
          _events.emit(UiEvent.ShowMessage("Order updated to ${newStatus.label}."))
        },
        onFailure = { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to update order status."))
        },
      )
    }
  }

  fun upsertProduct(
    existingProductId: String?,
    sku: String,
    name: String,
    description: String,
    category: ProductCategory,
    unitLabel: String,
    price: Double,
    stockQty: Long,
    lowStockThreshold: Long,
    active: Boolean,
    onDone: () -> Unit,
  ) {
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = repository.upsertProduct(
        existingProductId = existingProductId,
        sku = sku,
        name = name,
        description = description,
        category = category,
        unitLabel = unitLabel,
        price = price,
        stockQty = stockQty,
        lowStockThreshold = lowStockThreshold,
        imageKey = category.wireValue.lowercase(),
        active = active,
      )
      _isSubmitting.value = false
      result.fold(
        onSuccess = {
          _events.emit(
            UiEvent.ShowMessage(
              if (existingProductId == null) "Product added to catalog." else "Product updated."
            )
          )
          onDone()
        },
        onFailure = { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to save product."))
        },
      )
    }
  }

  fun adjustStock(productId: String, newStock: Long) {
    viewModelScope.launch {
      val result = repository.adjustProductStock(productId, newStock)
      result.onFailure { err ->
        _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to update stock."))
      }
    }
  }

  fun seedStarterCatalog() {
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = repository.seedStarterCatalogIfEmpty()
      _isSubmitting.value = false
      result.fold(
        onSuccess = { _events.emit(UiEvent.ShowMessage("JSK starter catalog loaded.")) },
        onFailure = { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to load catalog."))
        },
      )
    }
  }

  fun saveProfile(
    displayName: String,
    phone: String,
    businessName: String,
    deliveryAddress: String,
    onDone: () -> Unit,
  ) {
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = repository.updateUserProfile(displayName, phone, businessName, deliveryAddress)
      _isSubmitting.value = false
      result.fold(
        onSuccess = {
          _events.emit(UiEvent.ShowMessage("Business profile saved."))
          onDone()
        },
        onFailure = { err ->
          _events.emit(UiEvent.ShowMessage(err.localizedMessage ?: "Failed to save profile."))
        },
      )
    }
  }

  private companion object {
    const val TAG = "JskMainVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
